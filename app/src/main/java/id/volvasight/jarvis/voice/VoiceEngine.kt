package id.volvasight.jarvis.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import id.volvasight.jarvis.data.JarvisSettings
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

/**
 * Mesin suara Jarvis. Dua jalur:
 *
 * 1. Online (settings.voiceEngine == "online"): suara neural Microsoft Edge
 *    readaloud — library voice baru (Andrew/Ava/Brian/Emma multilingual + Jawa/Sunda), Gadis/Ardi lama dibuang. JUJUR:
 *    di jalur ini teks yang diucapkan DIKIRIM ke server Microsoft untuk
 *    disintesis jadi MP3. Jangan pakai jalur ini untuk teks yang tidak boleh
 *    keluar HP; pilih TTS bawaan HP di Pengaturan kalau keberatan.
 * 2. Bawaan HP (voiceEngine selain "online", atau fallback otomatis kalau
 *    online gagal/offline/timeout): TextToSpeech Android, teks tidak keluar HP.
 *
 * speak() TIDAK mengecek settings.ttsOn — itu tugas caller (MainActivity /
 * WakeService). testSpeak() sengaja mengabaikan ttsOn supaya tombol tes di
 * Pengaturan tetap bunyi.
 *
 * Ucapan baru selalu memotong ucapan sebelumnya (stop/interrupt thread-safe
 * lewat counter generasi). Setelah shutdown(), engine tidak bisa dipakai lagi;
 * buat instance baru.
 */
class VoiceEngine(context: Context) {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    @Volatile private var generation = 0
    @Volatile private var shutDown = false

    // Semua field di bawah dijaga [lock], kecuali tts/ttsReady/ttsFailed.
    private var webSocket: WebSocket? = null
    private var mediaPlayer: MediaPlayer? = null
    private var timeoutRunnable: Runnable? = null
    private var completion: CompletableDeferred<Unit>? = null
    private var pendingLocal: PendingLocal? = null
    private var ttsCreating = false

    private val _amplitude = MutableStateFlow(0f)

    /**
     * Amplitudo bicara 0..1 real-time untuk animasi orb yang hidup mengikuti
     * kata: jalur online dari gelombang audio asli (Visualizer di sesi
     * MediaPlayer), jalur TTS bawaan dari denyut per rentang kata
     * (UtteranceProgressListener.onRangeStart) + envelope decay. Diam = 0.
     */
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)

    /**
     * True selama ucapan sedang disiapkan/dibacakan (online maupun bawaan
     * HP). UI memakainya untuk tombol STOP bicara + tap orb; [stop]
     * memotong player/TTS dan mengembalikan ini ke false + amplitudo 0.
     */
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    @Volatile private var visualizer: Visualizer? = null
    @Volatile private var decayRunning = false
    @Volatile private var rangeSeenGen = -1
    private val pulseRunnables = mutableListOf<Runnable>()

    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    @Volatile private var ttsFailed = false

    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // WebSocket: batasnya timeout kita sendiri
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private data class PendingLocal(val gen: Int, val text: String, val settings: JarvisSettings)

    init {
        // Siapkan TTS bawaan sejak awal supaya hasIndonesianVoice() cepat
        // terjawab dan fallback tidak menunggu inisialisasi.
        ensureTts()
    }

    /** Ucapkan [text] secara async, memotong ucapan sebelumnya. Caller mengecek ttsOn. */
    fun speak(text: String, settings: JarvisSettings) {
        speakInternal(text, settings)
    }

    /** Kalimat tes suara; mengabaikan ttsOn. Selesai saat ucapan kelar/dipotong/timeout. */
    suspend fun testSpeak(settings: JarvisSettings) {
        val done = speakInternal(TEST_SENTENCE, settings)
        withTimeoutOrNull(TEST_TIMEOUT_MS) { done.await() }
    }

    /** Potong ucapan yang sedang jalan (online maupun bawaan HP). */
    fun stop() {
        synchronized(lock) {
            generation++
            cancelCurrentLocked()
        }
    }

    /** Lepas semua resource. Instance tidak bisa dipakai lagi sesudah ini. */
    fun shutdown() {
        val engine: TextToSpeech?
        synchronized(lock) {
            if (shutDown) return
            shutDown = true
            generation++
            cancelCurrentLocked()
            engine = tts
            tts = null
            ttsReady = false
        }
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        runCatching { http.dispatcher.executorService.shutdown() }
        runCatching { http.connectionPool.evictAll() }
    }

    /**
     * Apakah TTS bawaan HP punya suara Bahasa Indonesia?
     * null = TTS belum siap, belum bisa dipastikan (jangan dianggap "tidak ada").
     */
    fun hasIndonesianVoice(): Boolean? {
        val engine = tts ?: return null
        if (!ttsReady) return null
        val voices = runCatching { engine.voices }.getOrNull()
        if (!voices.isNullOrEmpty()) {
            return voices.any { isIndonesian(it.locale) }
        }
        val availability = runCatching {
            engine.isLanguageAvailable(Locale("id", "ID"))
        }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        return availability >= TextToSpeech.LANG_AVAILABLE
    }


    // ------------------------------------------------------ amplitudo bicara

    /** Smoothing attack cepat, decay lambat, supaya orb menyentak per suku kata. */
    private fun pushAmplitude(target: Float) {
        val t = target.coerceIn(0f, 1f)
        val cur = _amplitude.value
        val coeff = if (t > cur) 0.70f else 0.30f
        _amplitude.value = cur + (t - cur) * coeff
    }

    /** Denyut sesaat (per kata) lalu envelope decay halus ke 0. */
    private fun pulseAmplitude(strength: Float) {
        val s = strength.coerceIn(0f, 1f)
        if (s > _amplitude.value) _amplitude.value = s
        startDecay()
    }

    private fun startDecay() {
        if (decayRunning) return
        decayRunning = true
        mainHandler.post(object : Runnable {
            override fun run() {
                val next = _amplitude.value * 0.78f
                if (next < 0.02f || shutDown) {
                    _amplitude.value = 0f
                    decayRunning = false
                } else {
                    _amplitude.value = next
                    mainHandler.postDelayed(this, 45L)
                }
            }
        })
    }

    private fun resetAmplitude() {
        synchronized(lock) {
            pulseRunnables.forEach { mainHandler.removeCallbacks(it) }
            pulseRunnables.clear()
        }
        _amplitude.value = 0f
    }

    /**
     * Denyut per kata terjadwal: fallback bila Visualizer tidak tersedia
     * (izin mic ditolak/OEM rewel) atau engine TTS tidak mengirim
     * onRangeStart ([skipIfRangeSeen]). Interval dari durasi total dibagi
     * jumlah kata; kekuatan denyut bervariasi mengikuti panjang kata.
     */
    private fun scheduleWordPulses(gen: Int, text: String, totalMs: Long, skipIfRangeSeen: Boolean) {
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return
        val interval = (totalMs / words.size).coerceIn(160L, 500L)
        words.forEachIndexed { index, word ->
            val runnable = Runnable {
                if (isCurrent(gen) && !(skipIfRangeSeen && rangeSeenGen == gen)) {
                    pulseAmplitude(0.45f + 0.09f * (word.length % 6))
                }
            }
            synchronized(lock) { if (isCurrent(gen)) pulseRunnables.add(runnable) }
            mainHandler.postDelayed(runnable, interval * index)
        }
    }

    /**
     * Pasang Visualizer ke sesi audio [player]: gelombang 8-bit unsigned
     * (tengah 128) dihitung RMS-nya jadi amplitudo. Butuh izin RECORD_AUDIO
     * (sudah diminta untuk mic). Gagal di sebagian OEM = return false,
     * caller memakai denyut per kata. API sesuai dokumentasi resmi Android
     * (developer.android.com/reference/android/media/audiofx/Visualizer).
     */
    private fun attachVisualizer(gen: Int, player: MediaPlayer): Boolean {
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return runCatching {
            val viz = Visualizer(player.audioSessionId)
            val range = Visualizer.getCaptureSizeRange()
            viz.captureSize = range[0].coerceAtLeast(128)
            val rate = minOf(20_000, Visualizer.getMaxCaptureRate())
            viz.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(
                    visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int,
                ) {
                    if (!isCurrent(gen) || waveform == null || waveform.isEmpty()) return
                    var sum = 0.0
                    for (b in waveform) {
                        val v = (b.toInt() and 0xFF) - 128
                        sum += v * v
                    }
                    val rms = sqrt(sum / waveform.size) / 128.0
                    pushAmplitude((rms * 2.4).pow(0.7).toFloat())
                }

                override fun onFftDataCapture(
                    visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int,
                ) = Unit
            }, rate, true, false)
            viz.enabled = true
            synchronized(lock) {
                if (isCurrent(gen)) visualizer = viz
                else runCatching { viz.release() }
            }
            isCurrent(gen)
        }.getOrDefault(false)
    }

    /** Lepas Visualizer. Panggil hanya sambil pegang [lock] atau saat finish. */
    private fun releaseVisualizerLocked() {
        visualizer?.let { viz ->
            runCatching { viz.enabled = false }
            runCatching { viz.setDataCaptureListener(null, 0, false, false) }
            runCatching { viz.release() }
        }
        visualizer = null
    }

    // ------------------------------------------------------------------ inti

    private fun speakInternal(rawText: String, settings: JarvisSettings): CompletableDeferred<Unit> {
        val text = cleanText(rawText)
        val done = CompletableDeferred<Unit>()
        val gen: Int
        synchronized(lock) {
            if (shutDown || text.isBlank()) {
                done.complete(Unit)
                return done
            }
            generation++
            gen = generation
            cancelCurrentLocked()
            completion = done
            _isSpeaking.value = true
        }
        if (settings.ttsProvider.isNotBlank() && settings.ttsApiKey.isNotBlank()) {
            speakPaid(gen, text, settings)
        } else if (settings.voiceEngine.equals("online", ignoreCase = true)) {
            speakOnline(gen, text, settings)
        } else {
            speakLocal(gen, text, settings)
        }
        return done
    }

    private fun isCurrent(gen: Int): Boolean = !shutDown && gen == generation

    private fun complete(gen: Int) {
        synchronized(lock) {
            if (gen == generation) {
                completion?.complete(Unit)
                _isSpeaking.value = false
            }
        }
        if (gen == generation) startDecay()
    }

    /** Batalkan websocket/player/TTS yang jalan. Panggil hanya sambil pegang [lock]. */
    private fun cancelCurrentLocked() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        runCatching { webSocket?.cancel() }
        webSocket = null
        releaseVisualizerLocked()
        pulseRunnables.forEach { mainHandler.removeCallbacks(it) }
        pulseRunnables.clear()
        _amplitude.value = 0f
        _isSpeaking.value = false
        mediaPlayer?.let { player ->
            runCatching { player.stop() }
            runCatching { player.release() }
        }
        mediaPlayer = null
        pendingLocal = null
        runCatching { tts?.stop() }
        completion?.complete(Unit)
        completion = null
    }

    // ------------------------------------------------- online: Edge neural

    private fun speakOnline(gen: Int, text: String, settings: JarvisSettings) {
        val settled = AtomicBoolean(false)
        val audio = ByteArrayOutputStream()

        fun fallback(@Suppress("UNUSED_PARAMETER") reason: String) {
            if (!settled.compareAndSet(false, true)) return
            synchronized(lock) {
                timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                timeoutRunnable = null
                if (gen == generation) webSocket = null
            }
            if (isCurrent(gen)) {
                // Gagal online (offline/ditolak/timeout): jangan diam,
                // ucapkan pakai TTS bawaan HP.
                speakLocal(gen, text, settings)
            }
        }

        val request = Request.Builder()
            .url(edgeUrl())
            .header("Origin", "https://www.microsoft.com")
            .header("User-Agent", EDGE_USER_AGENT)
            .build()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!isCurrent(gen)) {
                    webSocket.cancel()
                    return
                }
                val timestamp = edgeTimestamp()
                val config = "X-Timestamp:$timestamp\r\n" +
                    "Content-Type:application/json; charset=utf-8\r\n" +
                    "Path:speech.config\r\n\r\n" +
                    "{\"context\":{\"synthesis\":{\"audio\":{" +
                    "\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\"," +
                    "\"wordBoundaryEnabled\":\"false\"}," +
                    "\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}"
                val ssmlFrame = "X-RequestId:${UUID.randomUUID().toString().replace("-", "")}\r\n" +
                    "Content-Type:application/ssml+xml\r\n" +
                    "X-Timestamp:${timestamp}Z\r\n" +
                    "Path:ssml\r\n\r\n" +
                    buildSsml(text, settings)
                if (!webSocket.send(config) || !webSocket.send(ssmlFrame)) {
                    fallback("kirim frame gagal")
                }
            }

            override fun onMessage(webSocket: WebSocket, textFrame: String) {
                if (!textFrame.contains("Path:turn.end")) return
                if (!settled.compareAndSet(false, true)) return
                synchronized(lock) {
                    timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                    timeoutRunnable = null
                    if (gen == generation) this@VoiceEngine.webSocket = null
                }
                runCatching { webSocket.close(1000, null) }
                val mp3 = synchronized(audio) { audio.toByteArray() }
                if (!isCurrent(gen)) return
                if (mp3.isEmpty()) {
                    speakLocal(gen, text, settings)
                } else {
                    playMp3(gen, mp3, text, settings)
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val raw = bytes.toByteArray()
                if (raw.size < 2) return
                val headerLength = ((raw[0].toInt() and 0xFF) shl 8) or (raw[1].toInt() and 0xFF)
                if (2 + headerLength > raw.size) return
                val header = String(raw, 2, headerLength, Charsets.UTF_8)
                if (!header.contains("Path:audio")) return
                synchronized(audio) {
                    audio.write(raw, 2 + headerLength, raw.size - 2 - headerLength)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                fallback("websocket gagal: ${t.message}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                // turn.end normal sudah men-settle; tutup tanpa turn.end = gagal.
                fallback("websocket ditutup sebelum selesai")
            }
        }

        val socket = runCatching { http.newWebSocket(request, listener) }.getOrNull()
        if (socket == null) {
            fallback("websocket tidak bisa dibuka")
            return
        }
        synchronized(lock) {
            if (isCurrent(gen) && !settled.get()) {
                webSocket = socket
                val timeout = Runnable { fallback("timeout ${ONLINE_TIMEOUT_MS}ms") }
                timeoutRunnable = timeout
                mainHandler.postDelayed(timeout, ONLINE_TIMEOUT_MS)
            } else {
                runCatching { socket.cancel() }
            }
        }
    }


    /**
     * TTS berbayar pakai API key Kyra sendiri (opsional): ElevenLabs atau
     * OpenAI. Teks dikirim ke penyedia itu; gagal -> jatuh ke Edge online.
     * Key tidak pernah di-log.
     */
    private fun speakPaid(gen: Int, text: String, settings: JarvisSettings) {
        Thread {
            val mp3 = runCatching {
                val json = org.json.JSONObject()
                val request = if (settings.ttsProvider.equals("elevenlabs", true)) {
                    val vid = settings.ttsVoiceId.ifBlank { "21m00Tcm4TlvDq8ikWAM" }
                    json.put("text", text).put("model_id", "eleven_multilingual_v2")
                    Request.Builder()
                        .url("https://api.elevenlabs.io/v1/text-to-speech/$vid")
                        .header("xi-api-key", settings.ttsApiKey)
                        .header("Accept", "audio/mpeg")
                        .post(json.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                } else {
                    json.put("model", "tts-1").put("input", text)
                        .put("voice", settings.ttsVoiceId.ifBlank { "nova" })
                        .put("response_format", "mp3")
                        .put("speed", settings.effVoiceRate.coerceIn(0.5f, 2.0f).toDouble())
                    Request.Builder()
                        .url("https://api.openai.com/v1/audio/speech")
                        .header("Authorization", "Bearer " + settings.ttsApiKey)
                        .post(json.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                }
                http.newCall(request).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.bytes() else null
                }
            }.getOrNull()
            if (!isCurrent(gen)) return@Thread
            if (mp3 != null && mp3.isNotEmpty()) playMp3(gen, mp3, text, settings)
            else speakOnline(gen, text, settings)
        }.start()
    }

    private fun playMp3(gen: Int, mp3: ByteArray, fallbackText: String, settings: JarvisSettings) {
        val file = File(appContext.cacheDir, "jarvis-voice-$gen.mp3")
        val written = runCatching { file.writeBytes(mp3) }.isSuccess
        if (!written) {
            if (isCurrent(gen)) speakLocal(gen, fallbackText, settings)
            return
        }
        mainHandler.post {
            if (!isCurrent(gen)) {
                runCatching { file.delete() }
                return@post
            }
            val player = MediaPlayer()
            var handedOff = false
            try {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                player.setDataSource(file.absolutePath)
                player.setOnPreparedListener { prepared ->
                    if (isCurrent(gen)) {
                        if (!attachVisualizer(gen, prepared)) {
                            val total = runCatching { prepared.duration.toLong() }
                                .getOrDefault(0L)
                            scheduleWordPulses(gen, fallbackText, total, skipIfRangeSeen = false)
                        }
                        runCatching { prepared.start() }
                            .onFailure { finishPlayer(gen, prepared, file, fallbackText, settings) }
                    } else {
                        finishPlayer(gen, prepared, file, null, settings)
                    }
                }
                player.setOnCompletionListener { done ->
                    finishPlayer(gen, done, file, null, settings)
                }
                player.setOnErrorListener { failed, _, _ ->
                    finishPlayer(gen, failed, file, fallbackText, settings)
                    true
                }
                synchronized(lock) {
                    if (isCurrent(gen)) {
                        mediaPlayer = player
                        handedOff = true
                    }
                }
                if (handedOff) {
                    player.prepareAsync()
                } else {
                    runCatching { player.release() }
                    runCatching { file.delete() }
                }
            } catch (e: Exception) {
                runCatching { player.release() }
                runCatching { file.delete() }
                if (isCurrent(gen)) speakLocal(gen, fallbackText, settings)
            }
        }
    }

    /**
     * Bersihkan [player]; kalau [fallbackText] tidak null berarti putar gagal
     * dan teks diucapkan ulang pakai TTS bawaan HP, selain itu ucapan selesai.
     */
    private fun finishPlayer(
        gen: Int,
        player: MediaPlayer,
        file: File,
        fallbackText: String?,
        settings: JarvisSettings,
    ) {
        synchronized(lock) {
            if (mediaPlayer === player) {
                mediaPlayer = null
                releaseVisualizerLocked()
            }
        }
        runCatching { player.release() }
        runCatching { file.delete() }
        if (!isCurrent(gen)) return
        if (fallbackText != null) {
            speakLocal(gen, fallbackText, settings)
        } else {
            complete(gen)
        }
    }

    private fun buildSsml(text: String, settings: JarvisSettings): String {
        val picked = id.volvasight.jarvis.data.EDGE_VOICE_LIBRARY
            .firstOrNull { it.id == settings.edgeVoiceId && it.id.isNotBlank() }
        val voiceName = picked?.id ?: settings.voicePreset.edgeVoice.ifBlank {
            if (isCowok(settings)) "en-US-AndrewMultilingualNeural"
            else "en-US-AvaMultilingualNeural"
        }
        val ratePercent = ((settings.effVoiceRate - 1f) * 100f).roundToInt().coerceIn(-50, 100)
        // Suara neural sudah bergender sendiri; pitch di sini murni dari
        // settings.voicePitch (penyesuaian gender hanya untuk TTS bawaan HP).
        val pitchHz = ((settings.effVoicePitch - 1f) * 50f).roundToInt().coerceIn(-50, 50)
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='${picked?.lang ?: "en-US"}'>" +
            "<voice name='$voiceName'>" +
            "<prosody pitch='${signed(pitchHz)}Hz' rate='${signed(ratePercent)}%' volume='+0%'>" +
            escapeXml(text) +
            "</prosody></voice></speak>"
    }

    private fun signed(value: Int): String = if (value >= 0) "+$value" else "$value"

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun edgeTimestamp(): String {
        val format = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT'Z (z)", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date())
    }

    private fun edgeUrl(): String {
        // TrustedClientToken di bawah adalah token publik bawaan fitur
        // readaloud Microsoft Edge (sama di semua instalasi Edge), BUKAN
        // secret Kyra. Sec-MS-GEC adalah token anti-penyalahgunaan yang
        // sekarang diminta Microsoft: SHA-256 dari waktu Windows (dibulatkan
        // ke 5 menit) + token publik itu, persis pola klien edge-tts.
        val connectionId = UUID.randomUUID().toString().replace("-", "")
        return "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&ConnectionId=$connectionId" +
            "&Sec-MS-GEC=${secMsGec()}" +
            "&Sec-MS-GEC-Version=1-$EDGE_VERSION"
    }

    private fun secMsGec(): String {
        var ticks = System.currentTimeMillis() / 1000 + WINDOWS_EPOCH_OFFSET_SECONDS
        ticks -= ticks % 300
        val fileTime = ticks * 10_000_000L
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$fileTime$TRUSTED_CLIENT_TOKEN".toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { byte -> "%02X".format(byte) }
    }

    // ------------------------------------------------------ bawaan HP (TTS)

    private fun ensureTts() {
        synchronized(lock) {
            if (shutDown || tts != null || ttsCreating) return
            ttsCreating = true
        }
        mainHandler.post {
            synchronized(lock) {
                ttsCreating = false
                if (shutDown || tts != null) return@post
            }
            val engine = runCatching {
                TextToSpeech(appContext) { status -> onTtsInit(status) }
            }.getOrNull()
            if (engine == null) {
                onTtsInit(TextToSpeech.ERROR)
                return@post
            }
            synchronized(lock) {
                if (shutDown) {
                    runCatching { engine.shutdown() }
                } else if (tts == null) {
                    tts = engine
                }
            }
        }
    }

    private fun onTtsInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsFailed = true
            val pending: PendingLocal?
            synchronized(lock) {
                pending = pendingLocal
                pendingLocal = null
            }
            // Tidak ada jalur suara yang tersisa; jangan gantung testSpeak().
            pending?.let { complete(it.gen) }
            return
        }
        val engine = tts ?: return
        runCatching {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    utteranceGen(utteranceId)?.let { gen ->
                        if (isCurrent(gen)) pulseAmplitude(0.6f)
                    }
                }

                // Dipanggil saat rentang kata/frasa mulai diucapkan (API 26+,
                // hanya bila engine TTS menyediakan timing): denyut orb
                // mengikuti kata yang sedang dibacakan.
                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    utteranceGen(utteranceId)?.let { gen ->
                        if (isCurrent(gen)) {
                            rangeSeenGen = gen
                            pulseAmplitude(0.5f + 0.08f * ((end - start).coerceAtLeast(1) % 6))
                        }
                    }
                }

                override fun onDone(utteranceId: String?) {
                    utteranceGen(utteranceId)?.let { complete(it) }
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    utteranceGen(utteranceId)?.let { gen ->
                        if (isCurrent(gen)) startDecay()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    utteranceGen(utteranceId)?.let { complete(it) }
                }
            })
        }
        ttsReady = true
        val pending: PendingLocal?
        synchronized(lock) {
            pending = pendingLocal
            pendingLocal = null
        }
        if (pending != null && isCurrent(pending.gen)) {
            speakLocalNow(pending.gen, pending.text, pending.settings)
        }
    }

    private fun utteranceGen(utteranceId: String?): Int? =
        utteranceId?.removePrefix(UTTERANCE_PREFIX)?.toIntOrNull()

    private fun speakLocal(gen: Int, text: String, settings: JarvisSettings) {
        if (!isCurrent(gen)) return
        when {
            ttsReady -> speakLocalNow(gen, text, settings)
            ttsFailed -> complete(gen)
            else -> {
                synchronized(lock) {
                    if (isCurrent(gen)) pendingLocal = PendingLocal(gen, text, settings)
                }
                ensureTts()
            }
        }
    }

    private fun speakLocalNow(gen: Int, text: String, settings: JarvisSettings) {
        val engine = tts
        if (engine == null || !ttsReady) {
            speakLocal(gen, text, settings)
            return
        }
        runCatching {
            engine.language = Locale("id", "ID")
            pickVoice(engine, settings)?.let { voice -> runCatching { engine.voice = voice } }
            engine.setSpeechRate(settings.effVoiceRate.coerceIn(0.5f, 2.0f))
            val genderPitch = if (isCowok(settings)) 0.9f else 1.05f
            engine.setPitch((genderPitch * settings.effVoicePitch).coerceIn(0.5f, 2.0f))
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "$UTTERANCE_PREFIX$gen")
            if (result == TextToSpeech.ERROR) {
                complete(gen)
            } else {
                val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
                val totalMs = (words * 340L / settings.effVoiceRate.coerceIn(0.5f, 2.0f)).toLong()
                scheduleWordPulses(gen, text, totalMs, skipIfRangeSeen = true)
            }
        }.onFailure {
            complete(gen)
        }
    }

    /**
     * Pilih voice id-ID terbaik: utamakan yang butuh jaringan / kualitas
     * tinggi (biasanya jauh lebih natural daripada voice lokal), hindari nama
     * mengandung "local" kalau ada alternatif, dan cocokkan gender dari nama
     * voice sebisa mungkin (heuristik — banyak voice tidak menamai gendernya,
     * pitch gender di speakLocalNow yang jadi penyesuaian utama).
     */
    private fun pickVoice(engine: TextToSpeech, settings: JarvisSettings): Voice? {
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        val indonesian = voices.filter { isIndonesian(it.locale) }
        if (indonesian.isEmpty()) return null
        val hasNonLocal = indonesian.any { !it.name.lowercase(Locale.ROOT).contains("local") }
        val cowok = isCowok(settings)
        return indonesian.maxByOrNull { voice ->
            val name = voice.name.lowercase(Locale.ROOT)
            var score = voice.quality / 10
            if (voice.isNetworkConnectionRequired) score += 100
            if (voice.quality >= Voice.QUALITY_HIGH) score += 50
            if (hasNonLocal && name.contains("local")) score -= 80
            // "female" mengandung "male": cek cewek dulu.
            val female = FEMALE_TOKENS.any { name.contains(it) }
            val male = !female && MALE_TOKENS.any { name.contains(it) }
            if (cowok) {
                if (male) score += 60
                if (female) score -= 60
            } else {
                if (female) score += 60
                if (male) score -= 60
            }
            score
        }
    }

    private fun isIndonesian(locale: Locale?): Boolean {
        val language = locale?.language?.lowercase(Locale.ROOT) ?: return false
        // Kode lama Bahasa Indonesia di Java/Android adalah "in".
        return language == "id" || language == "in"
    }

    private fun isCowok(settings: JarvisSettings): Boolean =
        settings.effVoiceGender.equals("cowok", ignoreCase = true)

    // ------------------------------------------------------------ teks bersih

    /** Buang markdown/emoji/URL/blok kode supaya tidak ikut dibacakan. */
    private fun cleanText(raw: String): String {
        var text = raw
        text = CODE_BLOCK.replace(text, " ")
        text = IMAGE.replace(text, " ")
        text = LINK.replace(text, "$1")
        text = URL.replace(text, " ")
        text = LINE_MARKER.replace(text, "")
        text = text.replace("**", "").replace("__", "").replace("~~", "")
        text = MARKDOWN_CHARS.replace(text, "")
        text = stripEmoji(text)
        text = WHITESPACE.replace(text, " ").trim()
        if (text.length > MAX_CHARS) {
            val cut = text.substring(0, MAX_CHARS)
            val boundary = maxOf(cut.lastIndexOf(". "), cut.lastIndexOf(' '))
            text = (if (boundary > MAX_CHARS / 2) cut.substring(0, boundary + 1) else cut).trim()
        }
        return text
    }

    private fun stripEmoji(text: String): String {
        val builder = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            val isEmoji = codePoint in 0x1F000..0x1FAFF ||
                codePoint in 0x2600..0x27BF ||
                codePoint in 0x2B00..0x2BFF ||
                codePoint == 0xFE0F || // variation selector
                codePoint == 0x200D // zero-width joiner
            if (!isEmoji) builder.appendCodePoint(codePoint)
            index += Character.charCount(codePoint)
        }
        return builder.toString()
    }

    private companion object {
        const val TEST_SENTENCE =
            "Halo Kyra, ini suara Jarvis. Semoga terdengar jelas dan natural ya. " +
                "Kalau kurang pas, kecepatan dan nada suaraku bisa kamu ubah di Pengaturan."
        const val MAX_CHARS = 1200
        const val ONLINE_TIMEOUT_MS = 12_000L
        const val TEST_TIMEOUT_MS = 30_000L
        const val UTTERANCE_PREFIX = "jarvis-"
        const val EDGE_VERSION = "130.0.2849.68"
        const val EDGE_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/$EDGE_VERSION"
        // Token publik fitur readaloud Edge, bukan secret (lihat edgeUrl()).
        const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        const val WINDOWS_EPOCH_OFFSET_SECONDS = 11_644_473_600L

        val FEMALE_TOKENS = listOf("female", "gadis", "sri", "wati", "perempuan", "wanita")
        val MALE_TOKENS = listOf("male", "ardi", "budi", "pria", "laki")

        val CODE_BLOCK = Regex("```.*?```", RegexOption.DOT_MATCHES_ALL)
        val IMAGE = Regex("!\\[[^]]*]\\([^)]*\\)")
        val LINK = Regex("\\[([^]]+)]\\([^)]*\\)")
        val URL = Regex("(https?://|www\\.)\\S+", RegexOption.IGNORE_CASE)
        // Awal baris: heading, blockquote, bullet, penomoran daftar.
        val LINE_MARKER = Regex(
            "^\\s*(?:#{1,6}\\s+|>\\s?|[-*+\\u2022]\\s+|\\d+[.)]\\s+)",
            RegexOption.MULTILINE,
        )
        val MARKDOWN_CHARS = Regex("[`*#>~]")
        val WHITESPACE = Regex("\\s+")
    }
}
