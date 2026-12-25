package id.volvasight.jarvis.ui

import android.Manifest
import android.content.Context
import android.media.AudioManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import id.volvasight.jarvis.data.BrainPreset
import id.volvasight.jarvis.data.BrainProfile
import id.volvasight.jarvis.data.VoicePreset
import id.volvasight.jarvis.data.EDGE_VOICE_LIBRARY
import id.volvasight.jarvis.data.HistoryStore
import id.volvasight.jarvis.data.JarvisSettings
import id.volvasight.jarvis.data.McpServer
import id.volvasight.jarvis.data.SecretCipher
import id.volvasight.jarvis.data.SettingsStore
import id.volvasight.jarvis.data.JarvisSkill
import id.volvasight.jarvis.data.SkillStatus
import id.volvasight.jarvis.data.SkillStore
import id.volvasight.jarvis.net.BrainClient
import id.volvasight.jarvis.net.BrainEvent
import id.volvasight.jarvis.net.AppApproval
import id.volvasight.jarvis.net.ChatTurn
import id.volvasight.jarvis.net.PhoneGuard
import id.volvasight.jarvis.net.RoomClient
import id.volvasight.jarvis.net.RoomMessage
import id.volvasight.jarvis.net.McpRisk
import id.volvasight.jarvis.phone.Capsule
import id.volvasight.jarvis.phone.HARD_BLOCKED_SUBSTRINGS
import id.volvasight.jarvis.phone.JarvisAccessibilityService
import id.volvasight.jarvis.phone.isHardBlocked
import id.volvasight.jarvis.proactive.ProactiveBus
import id.volvasight.jarvis.proactive.ProactiveLogic
import id.volvasight.jarvis.proactive.ProactiveScheduler
import id.volvasight.jarvis.proactive.ProactiveStore
import id.volvasight.jarvis.proactive.Reminder
import id.volvasight.jarvis.voice.BargeInMonitor
import id.volvasight.jarvis.voice.MicCapture
import id.volvasight.jarvis.voice.SpeakerVerifier
import id.volvasight.jarvis.voice.VoiceEngine
import id.volvasight.jarvis.voice.WakeService
import id.volvasight.jarvis.update.UpdateInfo
import id.volvasight.jarvis.update.UpdateManager
import android.provider.Settings as AndroidSettings
import android.net.Uri
import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Aksen UI mengikuti gaya animasi pilihan Kyra (di-set di JarvisApp).
private var Cyan by mutableStateOf(Color(0xFFFF8A00))
private var CyanSoft by mutableStateOf(Color(0xFFFFC46B))
internal val Ink = Color(0xFFE6FBFF)
internal val Muted = Color(0xFF7D97A1)
private val Panel = Color(0xFF10181C)
private val Line = Color(0xFF1D2B31)
internal val Danger = Color(0xFFFCA5A5)

enum class JarvisTab(val label: String) { NGOBROL("Ngobrol"), MATA("Mata"), CHAT("Chat"), BROWSER("Browser"), CODING("Coding"), KANTOR("Kantor"), SKILL("Skill"), ATUR("Pengaturan") }
enum class JarvisState(val label: String) {
    SIAGA("SIAGA"), MENDENGARKAN("MENDENGARKAN"), BERPIKIR("BERPIKIR"),
}

/**
 * Perintah potong bicara (barge-in): ucapan pendek yang kata pertamanya
 * stop/diam/berhenti/cukup, mis. "stop", "diam dulu", "berhenti Jarvis".
 * Kalimat panjang yang kebetulan mengandung kata itu bukan perintah stop,
 * supaya pertanyaan biasa tidak terpotong. Tidak diteruskan ke otak.
 */
internal fun isStopCommand(heard: String): Boolean {
    val words = heard.lowercase()
        .replace(Regex("[^a-z\\s]"), " ")
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    if (words.isEmpty() || words.size > 3) return false
    return words.first() in setOf("stop", "diam", "berhenti", "cukup")
}

/**
 * Mode "Tanya Paijo": perintah diawali "tanya paijo ..." diteruskan ke Paijo
 * ASLI lewat grup Kantor (relay), bukan ke otak model. Kembalikan isi
 * pertanyaannya, atau null bila bukan perintah tanya-paijo / kosong.
 */
internal fun parseAskPaijo(raw: String): String? {
    val text = raw.trim()
    val match = Regex("(?i)^tanya\\s+paijo\\b[\\s,:-]*").find(text) ?: return null
    return text.substring(match.range.last + 1).trim().ifBlank { null }
}

/**
 * Ambil jawaban Paijo dari pesan grup: hanya pesan penulis "paijo" yang
 * menyebut penanda [jarvis-ask:<id>] persis. Penanda + sapaan @jarvis
 * dibuang dari teks jawaban. Null bila bukan jawaban untuk id ini.
 */
internal fun extractPaijoAnswer(author: String, body: String, askId: String): String? {
    if (!author.equals("paijo", ignoreCase = true)) return null
    val marker = "[jarvis-ask:$askId]"
    if (!body.contains(marker)) return null
    return body.replace(marker, "")
        .replace(Regex("(?i)@jarvis\\b"), "")
        .trim().ifBlank { null }
}

class PendingApproval(val tool: String, val args: JSONObject) {
    val deferred = CompletableDeferred<Boolean>()
}

class PendingAppApproval(val pkg: String) {
    val deferred = CompletableDeferred<AppApproval>()
}

class PendingRisky(val description: String) {
    val deferred = CompletableDeferred<Boolean>()
}

class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_VOICE_COMMAND = "voice_command" }

    private val voiceCommand = mutableStateOf<String?>(null)
    private val sharedText = mutableStateOf<String?>(null)

    private fun extractShare(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        return listOf(subject, text).filter { it.isNotBlank() }
            .joinToString("\n").ifBlank { null }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_VOICE_COMMAND)?.let { voiceCommand.value = it }
        extractShare(intent)?.let { sharedText.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voiceCommand.value = intent?.getStringExtra(EXTRA_VOICE_COMMAND)
        sharedText.value = extractShare(intent)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Cyan, background = Color.Black, surface = Panel,
                    onBackground = Ink, onSurface = Ink,
                ),
            ) {
                JarvisApp(
                    voiceCommand.value, { voiceCommand.value = null },
                    sharedText.value, { sharedText.value = null },
                )
            }
        }
    }
}

@Composable
private fun JarvisApp(
    voiceCommand: String?,
    onVoiceConsumed: () -> Unit,
    sharedText: String? = null,
    onShareConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsStore = remember { SettingsStore(context) }
    val historyStore = remember { HistoryStore(context) }
    val brain = remember { BrainClient() }
    val skillStore = remember { SkillStore(context) }

    var settings by remember { mutableStateOf(settingsStore.load()) }
    var tab by remember { mutableStateOf(JarvisTab.NGOBROL) }
    var state by remember { mutableStateOf(JarvisState.SIAGA) }
    var spokenText by remember { mutableStateOf("Halo Kyra.") }
    var memoraOk by remember { mutableStateOf<Boolean?>(null) }
    var pendingApproval by remember { mutableStateOf<PendingApproval?>(null) }
    var pendingApp by remember { mutableStateOf<PendingAppApproval?>(null) }
    var pendingRisky by remember { mutableStateOf<PendingRisky?>(null) }
    var stopped by remember { mutableStateOf(false) }
    var micMuted by remember { mutableStateOf(false) }
    // Mode panggilan ala voice call: selama panggilan mic+suara dua arah
    // mulus (loop dengar, barge-in), tombol mute/speaker/akhiri + durasi.
    var inCall by remember { mutableStateOf(false) }
    var callStartedAt by remember { mutableStateOf(0L) }
    var callSeconds by remember { mutableStateOf(0L) }
    var speakerOn by remember { mutableStateOf(true) }
    LaunchedEffect(inCall) {
        if (!inCall) return@LaunchedEffect
        while (true) {
            callSeconds = (System.currentTimeMillis() - callStartedAt) / 1000
            delay(500)
        }
    }
    fun applyCallAudio() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (inCall) {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION") am.isSpeakerphoneOn = speakerOn
        } else {
            am.mode = AudioManager.MODE_NORMAL
            @Suppress("DEPRECATION") am.isSpeakerphoneOn = false
        }
    }
    // Tombol "Tanya Paijo" di Ngobrol: perintah berikutnya diteruskan ke Paijo.
    var askPaijoArmed by remember { mutableStateOf(false) }
    // Auto-hide navbar (layar Ngobrol): header+tab+baris mic sembunyi setelah
    // ±3 detik tanpa sentuhan, tinggal orb+status. Sentuh layar / swipe dari
    // bawah memunculkan lagi; tidak pernah terkunci.
    var chromeVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableStateOf(0) }
    fun pokeChrome() { chromeVisible = true; interactionTick++ }
    val chromeShown = tab != JarvisTab.NGOBROL || !settings.navbarAutoHide || chromeVisible
    LaunchedEffect(tab, settings.navbarAutoHide, interactionTick, pendingApproval, pendingApp, pendingRisky) {
        if (tab != JarvisTab.NGOBROL || !settings.navbarAutoHide) return@LaunchedEffect
        if (pendingApproval != null || pendingApp != null || pendingRisky != null) return@LaunchedEffect
        delay(3000)
        chromeVisible = false
    }
    val roomMessages = remember { mutableStateListOf<RoomMessage>() }
    var roomStatus by remember { mutableStateOf("Belum dicek.") }
    var notice by remember { mutableStateOf<String?>(null) }
    // Update in-app: cek otomatis maks 1x/jam saat aplikasi dibuka.
    // Hanya memberi tahu; unduh+pasang tetap tap Kyra di Pengaturan → Update.
    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        if (now - settings.lastUpdateCheckAt > 3_600_000L) {
            settingsStore.saveLastUpdateCheckAt(now)
            settings = settings.copy(lastUpdateCheckAt = now)
            runCatching { UpdateManager.check(settings.updateGithubToken) }.onSuccess { info ->
                val (currentName, currentCode) = UpdateManager.currentVersion(context)
                if (info.isNewerThan(currentName, currentCode)) {
                    notice = "Update Jarvis ${info.versionName} tersedia Kyra. " +
                        "Buka Pengaturan → Update untuk unduh & pasang dari dalam aplikasi."
                }
            } // gagal cek otomatis: diam saja, jangan ganggu Kyra
        }
    }
    val turns = remember { mutableStateListOf<ChatTurn>().apply { addAll(historyStore.load()) } }
    var sendJob by remember { mutableStateOf<Job?>(null) }
    val orbStyle = OrbStyle.entries[(settings.orbStyle - 1).coerceIn(0, 2)]
    Cyan = orbStyle.accent
    CyanSoft = orbStyle.accentSoft

    // --- Suara: natural online (Edge neural) / bawaan HP, cewek-cowok ---
    val voice = remember { VoiceEngine(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    // Orb hidup mengikuti suara: amplitudo bicara Jarvis (VoiceEngine) dan
    // amplitudo mic Kyra (onRmsChanged), diambil yang terbesar per frame.
    val speakAmplitude = voice.amplitude.collectAsState()
    val isSpeaking = voice.isSpeaking.collectAsState().value
    var micAmplitude by remember { mutableFloatStateOf(0f) }
    val orbAmplitude: () -> Float = {
        maxOf(speakAmplitude.value, if (micMuted) 0f else micAmplitude)
    }
    fun speak(text: String) {
        if (settings.ttsOn) voice.speak(text, settings)
    }

    fun persist() = historyStore.save(turns.toList())

    val phoneGuard = remember {
        object : PhoneGuard {
            override suspend fun approveApp(pkg: String): AppApproval {
                val pending = PendingAppApproval(pkg)
                pendingApp = pending
                return try { pending.deferred.await() } finally { pendingApp = null }
            }
            override suspend fun approveRisky(description: String): Boolean {
                val pending = PendingRisky(description)
                pendingRisky = pending
                return try { pending.deferred.await() } finally { pendingRisky = null }
            }
            override fun isAppAllowed(pkg: String): Boolean = pkg in settingsStore.allowedApps()
            override fun rememberApp(pkg: String) = settingsStore.allowApp(pkg)
        }
    }

    /**
     * Relay ke Paijo asli lewat grup Kantor: posting @paijo berpenanda unik,
     * pantau balasan Paijo yang menyebut penanda itu (polling hemat 10 detik,
     * maks 3 menit), lalu tampilkan + ucapkan. Timeout jujur di UI.
     */
    fun askPaijo(question: String, onDone: ((String) -> Unit)? = null) {
        if (sendJob?.isActive == true) return
        stopped = false
        turns.add(ChatTurn("user", "Tanya Paijo: $question"))
        spokenText = "Menanyakan ke Paijo…"
        persist()
        if (settings.officeToken.isBlank()) {
            val msg = "Jarvis belum gabung grup Kantor Kyra, jadi belum bisa tanya Paijo. " +
                "Gabung dulu di tab Kantor ya."
            turns.add(ChatTurn("trace", msg)); spokenText = msg; persist()
            tab = JarvisTab.KANTOR
            return
        }
        state = JarvisState.BERPIKIR
        sendJob = scope.launch {
            try {
                val room = RoomClient(settings)
                val askId = (System.currentTimeMillis() % 100000000).toString(36)
                val marker = "[jarvis-ask:$askId]"
                room.post(
                    "@paijo $marker Kyra bertanya lewat Jarvis: $question\n" +
                        "Balas di grup ini dan sebut penanda $marker persis di jawabanmu " +
                        "supaya Jarvis bisa meneruskannya ke Kyra.",
                )
                turns.add(ChatTurn("trace", "Pertanyaan terkirim ke Paijo di grup, menunggu balasan…"))
                persist()
                var answer: String? = null
                val deadline = System.currentTimeMillis() + 3 * 60 * 1000L
                while (answer == null && !stopped && System.currentTimeMillis() < deadline) {
                    delay(10_000)
                    val fetched = runCatching { room.fetch(0, 100) }.getOrNull() ?: continue
                    answer = fetched.messages
                        .mapNotNull { extractPaijoAnswer(it.author, it.body, askId) }
                        .lastOrNull()
                }
                if (answer != null) {
                    val reply = "Kata Paijo: $answer"
                    turns.add(ChatTurn("assistant", reply))
                    spokenText = reply
                    persist()
                    speak(reply)
                    onDone?.invoke(reply)
                } else if (!stopped) {
                    val msg = "Paijo belum membalas dalam 3 menit Kyra. Pertanyaannya sudah " +
                        "ada di grup Kantor, jawabannya bisa kamu lihat di sana nanti."
                    turns.add(ChatTurn("trace", msg)); spokenText = msg; persist()
                }
            } catch (e: Exception) {
                val msg = e.message ?: "Gagal menghubungi grup Kantor Kyra."
                turns.add(ChatTurn("trace", msg)); spokenText = msg; persist()
            } finally {
                state = JarvisState.SIAGA
            }
        }
    }

    fun send(raw: String, onDone: ((String) -> Unit)? = null) {
        val text = raw.trim()
        if (text.isEmpty() || sendJob?.isActive == true) return
        // Mode Tanya Paijo: awalan "tanya paijo ..." atau tombol Ngobrol.
        if (settings.tanyaPaijo) {
            val question = parseAskPaijo(text) ?: if (askPaijoArmed) text else null
            if (question != null) {
                askPaijoArmed = false
                askPaijo(question, onDone)
                return
            }
        }
        askPaijoArmed = false
        stopped = false
        turns.add(ChatTurn("user", text))
        spokenText = "“$text”"
        persist()
        state = JarvisState.BERPIKIR
        sendJob = scope.launch {
            try {
                val history = turns.filter { it.role == "user" || it.role == "assistant" }
                val reply = brain.chat(
                    settings = settings,
                    history = history,
                    onEvent = { event ->
                        when (event) {
                            is BrainEvent.Trace -> { turns.add(ChatTurn("trace", event.text)); persist() }
                            is BrainEvent.MemoraStatus -> memoraOk = event.ok
                        }
                    },
                    approveWrite = { tool, args ->
                        val pending = PendingApproval(tool, args)
                        pendingApproval = pending
                        try { pending.deferred.await() } finally { pendingApproval = null }
                    },
                    context = context,
                    phoneGuard = phoneGuard,
                    isStopped = { stopped },
                    skillContext = skillStore.promptContext(text),
                )
                turns.add(ChatTurn("assistant", reply))
                spokenText = reply
                persist()
                speak(reply)
                onDone?.invoke(reply)
            } catch (e: Exception) {
                val msg = e.message ?: "Ada yang gagal Kyra, coba lagi ya."
                turns.add(ChatTurn("trace", msg))
                spokenText = msg
                persist()
            } finally {
                state = JarvisState.SIAGA
            }
        }
    }

    /** Potong bicara saja (tombol STOP/tap orb/suara "stop"/gestur telapak):
     *  player/TTS berhenti, amplitudo orb 0, status kembali Siaga. */
    fun stopSpeaking() {
        voice.stop()
        micAmplitude = 0f
        if (state != JarvisState.BERPIKIR) state = JarvisState.SIAGA
        spokenText = "Berhenti Kyra."
    }

    fun stopAll() {
        stopped = true
        sendJob?.cancel()
        sendJob = null
        pendingApproval?.deferred?.complete(false)
        pendingApp?.deferred?.complete(AppApproval.TOLAK)
        pendingRisky?.deferred?.complete(false)
        scope.launch { Capsule.hide(context) }
        micAmplitude = 0f
        voice.stop()
        state = JarvisState.SIAGA
        spokenText = "Berhenti Kyra."
    }

    // Share-to-Jarvis: teks/link yang Kyra bagikan masuk chat sebagai pesan.
    LaunchedEffect(sharedText) {
        val shared = sharedText?.trim().orEmpty()
        if (shared.isNotBlank()) {
            onShareConsumed()
            tab = JarvisTab.CHAT
            send(shared)
        }
    }
    // Proaktif: jadwalkan ulang pengingat/briefing + dengarkan pengumuman
    // (notifikasi penting/pengingat/briefing) untuk dibacakan saat app hidup.
    LaunchedEffect(Unit) { runCatching { ProactiveScheduler.rescheduleAll(context) } }
    LaunchedEffect(Unit) {
        ProactiveBus.announcements.collect { text ->
            turns.add(ChatTurn("trace", text))
            spokenText = text
            persist()
            speak(text)
        }
    }

    // --- SpeechRecognizer id-ID ---
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    val micCapture = remember { MicCapture() }
    DisposableEffect(Unit) {
        onDispose { recognizer?.destroy(); micCapture.stop() }
    }
    var lastRejectNoticeAt by remember { mutableStateOf(0L) }
    var lastSkipNoticeAt by remember { mutableStateOf(0L) }
    fun stopListeningNow() {
        recognizer?.cancel()
        micCapture.stop()
        micAmplitude = 0f
        if (state == JarvisState.MENDENGARKAN) state = JarvisState.SIAGA
    }
    // Mic WAJIB berhenti total saat Jarvis bicara (tes HP Kyra: mic selalu on
    // membuat dia tidak bisa dengar Jarvis + gema sendiri). Lanjut lagi
    // otomatis setelah bicara selesai lewat loop mic di bawah. STOP bicara
    // tetap lewat tombol/tap orb/gestur telapak.
    val bargeIn = remember { BargeInMonitor() }
    DisposableEffect(Unit) { onDispose { bargeIn.stop() } }
    LaunchedEffect(isSpeaking) {
        if (isSpeaking) {
            stopListeningNow()
            // Barge-in ala voice call: Kyra bicara menyela = TTS berhenti,
            // lalu mic langsung dengar lagi (loop mic selalu on). Deteksi
            // pakai AEC + ambang keras berkelanjutan agar gema Jarvis
            // sendiri tidak memotong dirinya.
            if ((settings.micSelaluOn || inCall) && !micMuted) {
                bargeIn.start { scope.launch { stopSpeaking() } }
            }
        } else {
            bargeIn.stop()
        }
    }
    fun startListening() {
        if (isSpeaking) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            notice = "HP ini tidak punya layanan pengenal suara Kyra. Ketik saja di Chat ya."
            return
        }
        val rec = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { state = JarvisState.MENDENGARKAN }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                // rmsdB Android kira-kira -2 (sepi) .. 10 (keras).
                micAmplitude = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { micAmplitude = 0f }
            override fun onError(error: Int) {
                micAmplitude = 0f
                micCapture.stop()
                if (isSpeaking) return
                state = JarvisState.SIAGA
                if (settings.micSelaluOn && !micMuted &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) return
                spokenText = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Tidak kedengaran jelas Kyra, coba lagi."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Sepi Kyra, aku siaga lagi."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mic belum diberikan Kyra."
                    else -> "Pengenal suara error ($error) Kyra."
                }
            }
            override fun onResults(results: Bundle?) {
                micAmplitude = 0f
                val heard = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                state = JarvisState.SIAGA
                if (heard.isBlank()) {
                    micCapture.stop()
                    spokenText = "Tidak kedengaran Kyra."
                    return
                }
                // Barge-in: "stop/diam/berhenti/cukup" memotong bicara
                // langsung, tidak diteruskan ke otak (dan tidak perlu
                // verifikasi suara: menghentikan itu selalu aman).
                if (isStopCommand(heard)) {
                    micCapture.stop()
                    if (isSpeaking) stopSpeaking() else stopAll()
                    return
                }
                if (!settings.hanyaSuaraSaya) {
                    send(heard)
                    return
                }
                // Verifikasi pembicara dulu: perintah hanya jalan bila suara cocok.
                val samples = micCapture.stop()
                spokenText = "Memeriksa suara…"
                scope.launch {
                    val owner = settingsStore.ownerEmbedding()
                    val result = if (owner == null) null else withContext(Dispatchers.Default) {
                        SpeakerVerifier.verify(context, owner, samples, settings.speakerThreshold)
                    }
                    when {
                        result?.ok == true -> send(heard)
                        // Fail-safe: audio verifikasi kosong (mic paralel bisu)
                        // = dilewati, perintah tetap jalan, dicatat hemat.
                        result == null || result.skipped -> {
                            val now = System.currentTimeMillis()
                            if (now - lastSkipNoticeAt > 30_000) {
                                lastSkipNoticeAt = now
                                turns.add(ChatTurn("trace",
                                    "Verifikasi suara dilewati (audio kosong), perintah dijalankan."))
                                persist()
                            }
                            send(heard)
                        }
                        else -> {
                            // Audio nyata, skor di bawah threshold: tolak,
                            // tapi jangan spam UI (maks 1x per 30 detik).
                            val now = System.currentTimeMillis()
                            if (now - lastRejectNoticeAt > 30_000) {
                                lastRejectNoticeAt = now
                                spokenText = "Suara tidak dikenali, perintah diabaikan."
                                turns.add(ChatTurn("trace",
                                    "Suara tidak dikenali (skor ${"%.2f".format(result.score)} < " +
                                        "${"%.2f".format(settings.speakerThreshold)}), perintah diabaikan."))
                                persist()
                            }
                        }
                    }
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val heard = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                // Barge-in secepatnya: dengar kata stop saat Jarvis bicara
                // = potong sekarang, jangan tunggu hasil final.
                if (isSpeaking && isStopCommand(heard)) {
                    recognizer?.cancel()
                    micCapture.stop()
                    stopSpeaking()
                    return
                }
                if (heard.isNotBlank()) spokenText = "“$heard”"
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        state = JarvisState.MENDENGARKAN
        spokenText = "Mendengarkan…"
        // Jalur AudioRecord paralel khusus verifikasi suara (recognizer tidak
        // memberi audio mentah). Gagal membuka mic = verifikasi gagal tertutup.
        if (settings.hanyaSuaraSaya) micCapture.start()
        rec.startListening(intent)
    }
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startListening()
        else notice = "Izin mic ditolak Kyra. Jarvis tetap bisa diajak chat ketik."
    }
    fun micTapped() {
        if (state == JarvisState.MENDENGARKAN) {
            recognizer?.stopListening()
            state = JarvisState.SIAGA
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(Unit) { Capsule.onStop = { stopAll() } }
    // Mic selalu on saat Jarvis dibuka (Pengaturan, default on): perintah langsung
    // tanpa wake word di dalam app. Berhenti saat mute, saat berpikir/bicara,
    // dan loop ini mati sendiri saat app background (komposisi berhenti).
    LaunchedEffect(settings.micSelaluOn, micMuted, tab, state, isSpeaking, inCall) {
        if ((!settings.micSelaluOn && !inCall) || micMuted || isSpeaking) return@LaunchedEffect
        if (tab == JarvisTab.ATUR || tab == JarvisTab.KANTOR || tab == JarvisTab.SKILL) return@LaunchedEffect
        if (state != JarvisState.SIAGA) return@LaunchedEffect
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@LaunchedEffect
        delay(250)
        if (state == JarvisState.SIAGA && !micMuted && !isSpeaking) startListening()
    }
    LaunchedEffect(voiceCommand) {
        val cmd = voiceCommand
        if (!cmd.isNullOrBlank()) {
            onVoiceConsumed()
            tab = JarvisTab.NGOBROL
            send(cmd)
        }
    }
    // Fase 4: pantau grup hemat kuota, hanya bila toggle on. Cek tiap 5 menit.
    LaunchedEffect(settings.pantauGrup, settings.officeToken) {
        if (!settings.pantauGrup || settings.officeToken.isBlank()) return@LaunchedEffect
        while (true) {
            runCatching { checkRoom(settings, settingsStore, skillStore, roomMessages) { msg, taskId ->
                send("Tugas dari grup Muse Talk: $msg") { reply ->
                    scope.launch {
                        runCatching {
                            val room = RoomClient(settings)
                            room.post("Laporan Jarvis: " + reply.take(1500), taskId)
                            if (!taskId.isNullOrBlank()) room.reportTask(taskId, reply.take(3000))
                        }
                    }
                }
            } }.onSuccess { roomStatus = it }
                .onFailure { roomStatus = it.message ?: "Grup tidak terjangkau." }
            delay(5 * 60 * 1000L)
        }
    }

    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            AnimatedVisibility(
                visible = chromeShown,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
            NavigationBar(containerColor = Color.Black) {
                JarvisTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item; pokeChrome() },
                        icon = { Text(when (item) {
                            JarvisTab.NGOBROL -> "◎"; JarvisTab.MATA -> "◉"; JarvisTab.CHAT -> "☰"
                            JarvisTab.BROWSER -> "🌐"; JarvisTab.CODING -> "</>"; JarvisTab.KANTOR -> "▦"; JarvisTab.SKILL -> "✦"; JarvisTab.ATUR -> "⚙"
                        }, color = if (tab == item) Cyan else Muted) },
                        label = { Text(item.label, fontSize = 12.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = CyanSoft, unselectedTextColor = Muted,
                            indicatorColor = Color(0xFF0E2A33),
                        ),
                    )
                }
            }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().background(Color.Black).padding(padding)
                // Sentuhan apa pun di layar Ngobrol memunculkan navbar lagi
                // (diamati di pass awal, tidak mengonsumsi sentuhan).
                .pointerInput(tab, settings.navbarAutoHide) {
                    if (tab != JarvisTab.NGOBROL || !settings.navbarAutoHide) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.any { it.pressed }) pokeChrome()
                        }
                    }
                },
        ) {
            AnimatedVisibility(
                visible = chromeShown,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
            ) { StatusHeader(settings, memoraOk) }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    JarvisTab.NGOBROL -> NgobrolScreen(
                        state = state, spokenText = spokenText, orbStyle = orbStyle,
                        onMic = { micTapped() }, onStop = { stopAll() },
                        isSpeaking = isSpeaking, onStopSpeaking = { stopSpeaking() },
                        onOpenChat = { tab = JarvisTab.CHAT },
                        micMuted = micMuted,
                        chromeVisible = chromeShown,
                        onPokeChrome = { pokeChrome() },
                        amplitude = orbAmplitude,
                        askPaijoArmed = askPaijoArmed,
                        onAskPaijo = {
                            if (settings.officeToken.isBlank()) {
                                notice = "Gabung grup dulu di tab Kantor ya Kyra, baru bisa tanya Paijo."
                                tab = JarvisTab.KANTOR
                            } else {
                                askPaijoArmed = true
                                spokenText = "Silakan tanya, nanti kuteruskan ke Paijo."
                                micTapped()
                            }
                        },
                        onToggleMute = { micMuted = !micMuted; if (micMuted) { micAmplitude = 0f; recognizer?.cancel(); state = JarvisState.SIAGA } },
                        inCall = inCall, callSeconds = callSeconds, speakerOn = speakerOn,
                        onStartCall = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (!granted) micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            inCall = true; callStartedAt = System.currentTimeMillis(); callSeconds = 0
                            micMuted = false; speakerOn = true; applyCallAudio()
                            spokenText = "Panggilan dimulai. Halo Kyra, aku dengar."
                            if (granted && state == JarvisState.SIAGA) startListening()
                        },
                        onEndCall = {
                            inCall = false; applyCallAudio()
                            stopSpeaking(); recognizer?.cancel(); micCapture.stop()
                            state = JarvisState.SIAGA; spokenText = "Panggilan berakhir Kyra."
                        },
                        onToggleSpeaker = { speakerOn = !speakerOn; applyCallAudio() },
                    )
                    JarvisTab.MATA -> MataScreen(
                        accent = Cyan, accentSoft = CyanSoft,
                        onGesture = { gesture ->
                            when (gesture) {
                                "Open_Palm" -> if (isSpeaking) stopSpeaking() else stopAll()
                                "Closed_Fist" -> { micMuted = true; recognizer?.cancel(); state = JarvisState.SIAGA; spokenText = "Mic dimatikan Kyra." }
                                "Thumb_Up" -> {
                                    pendingApproval?.deferred?.complete(true)
                                    pendingRisky?.deferred?.complete(true)
                                    pendingApp?.deferred?.complete(AppApproval.SEKALI)
                                }
                                "Thumb_Down" -> {
                                    pendingApproval?.deferred?.complete(false)
                                    pendingRisky?.deferred?.complete(false)
                                    pendingApp?.deferred?.complete(AppApproval.TOLAK)
                                }
                                else -> spokenText = "Gestur $gesture terlihat Kyra."
                            }
                        },
                        onSendToChat = { text -> tab = JarvisTab.CHAT; send(text) },
                        onNotice = { notice = it },
                    )
                    JarvisTab.CHAT -> ChatScreen(
                        turns = turns, busy = state == JarvisState.BERPIKIR,
                        isSpeaking = isSpeaking, onStopSpeaking = { stopSpeaking() },
                        onSend = { send(it) }, onMic = { micTapped() }, onStop = { stopAll() },
                    )
                    JarvisTab.BROWSER -> BrowserScreen(
                        accent = Cyan, accentSoft = CyanSoft,
                        onStop = { stopAll() },
                    )
                    JarvisTab.CODING -> CodingScreen(
                        accent = Cyan, accentSoft = CyanSoft,
                        settings = settings,
                        onSaveSettings = { updated ->
                            try {
                                settingsStore.save(updated)
                                settings = settingsStore.load()
                                notice = "Token coding tersimpan terenkripsi Kyra."
                            } catch (e: SecretCipher.Unavailable) {
                                notice = e.message
                            }
                        },
                        onNotice = { notice = it },
                    )
                    JarvisTab.KANTOR -> KantorScreen(
                        settings = settings, messages = roomMessages, status = roomStatus,
                        onJoined = { token ->
                            val updated = settings.copy(officeToken = token)
                            runCatching { settingsStore.save(updated); settings = settingsStore.load() }
                            roomStatus = "Sudah gabung grup sebagai ${settings.officeName} Kyra."
                        },
                        onCheck = {
                            scope.launch {
                                roomStatus = "Mengecek grup…"
                                runCatching { checkRoom(settings, settingsStore, skillStore, roomMessages) { msg, taskId ->
                                    send("Tugas dari grup Muse Talk: $msg") { reply ->
                                        scope.launch {
                                            runCatching {
                                                val room = RoomClient(settings)
                                                room.post("Laporan Jarvis: " + reply.take(1500), taskId)
                                                if (!taskId.isNullOrBlank()) room.reportTask(taskId, reply.take(3000))
                                            }
                                        }
                                    }
                                } }.onSuccess { roomStatus = it }
                                    .onFailure { roomStatus = it.message ?: "Grup tidak terjangkau." }
                            }
                        },
                        onNotice = { notice = it },
                    )
                    JarvisTab.SKILL -> SkillScreen(
                        skillStore = skillStore,
                        onNotice = { notice = it },
                    )
                    JarvisTab.ATUR -> SettingsScreen(
                        initial = settings, brain = brain,
                        onSave = { updated ->
                            try {
                                settingsStore.save(updated)
                                settings = settingsStore.load()
                                runCatching { ProactiveScheduler.rescheduleAll(context) }
                                notice = "Pengaturan tersimpan Kyra."
                            } catch (e: SecretCipher.Unavailable) {
                                notice = e.message
                            }
                        },
                        onClearHistory = {
                            turns.clear(); historyStore.clear()
                            notice = "Riwayat chat dihapus Kyra. Memora tidak disentuh."
                        },
                        onNotice = { notice = it },
                        onMemoraStatus = { memoraOk = it },
                        onResetAllowedApps = {
                            settingsStore.resetAllowedApps()
                            notice = "Izin aplikasi tangan direset Kyra."
                        },
                    )
                }
            }
        }
    }

    pendingApproval?.let { pending ->
        AlertDialog(
            onDismissRequest = { pending.deferred.complete(false) },
            containerColor = Panel,
            title = { Text("Izin dulu ya Kyra", color = CyanSoft) },
            text = {
                Column {
                    Text("Jarvis mau melakukan aksi ini (${pending.tool}):", color = Ink)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        pending.args.toString(2).take(1200),
                        color = Muted, fontSize = 13.sp,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { pending.deferred.complete(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF04222B)),
                ) { Text("Setuju") }
            },
            dismissButton = {
                TextButton(onClick = { pending.deferred.complete(false) }) {
                    Text("Batal", color = Danger)
                }
            },
        )
    }

    pendingApp?.let { pending ->
        AlertDialog(
            onDismissRequest = { pending.deferred.complete(AppApproval.TOLAK) },
            containerColor = Panel,
            title = { Text("Izin aplikasi", color = CyanSoft) },
            text = {
                Text(
                    "Jarvis mau memakai aplikasi ${pending.pkg} di HP-mu. Izinkan?",
                    color = Ink,
                )
            },
            confirmButton = {
                Button(
                    onClick = { pending.deferred.complete(AppApproval.SELALU) },
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF04222B)),
                ) { Text("Izinkan selalu") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pending.deferred.complete(AppApproval.SEKALI) }) {
                        Text("Sekali ini", color = CyanSoft)
                    }
                    TextButton(onClick = { pending.deferred.complete(AppApproval.TOLAK) }) {
                        Text("Tolak", color = Danger)
                    }
                }
            },
        )
    }

    pendingRisky?.let { pending ->
        AlertDialog(
            onDismissRequest = { pending.deferred.complete(false) },
            containerColor = Panel,
            title = { Text("Aksi berisiko", color = CyanSoft) },
            text = { Text(pending.description, color = Ink) },
            confirmButton = {
                Button(
                    onClick = { pending.deferred.complete(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF04222B)),
                ) { Text("Setuju") }
            },
            dismissButton = {
                TextButton(onClick = { pending.deferred.complete(false) }) {
                    Text("Batal", color = Danger)
                }
            },
        )
    }

    notice?.let { text ->
        AlertDialog(
            onDismissRequest = { notice = null },
            containerColor = Panel,
            text = { Text(text, color = Ink) },
            confirmButton = {
                TextButton(onClick = { notice = null }) { Text("OK", color = CyanSoft) }
            },
        )
    }
}

@Composable
private fun StatusHeader(settings: JarvisSettings, memoraOk: Boolean?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("JARVIS", color = Ink, fontWeight = FontWeight.Bold, letterSpacing = 3.sp, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        val active = settings.activeBrains
        val brainLabel = when {
            active.isEmpty() -> "otak belum diatur"
            active.size == 1 -> "otak ${active.first().displayName}"
            else -> "otak ${active.first().displayName} (+${active.size - 1} cadangan)"
        }
        val memoraLabel = when {
            !settings.memoraReady -> "Memora belum diatur"
            memoraOk == true -> "Memora tersambung"
            memoraOk == false -> "Memora tidak terjangkau"
            else -> "Memora siap"
        }
        Text(
            "$brainLabel · $memoraLabel",
            color = if (memoraOk == false) Danger else Muted, fontSize = 11.sp,
        )
    }
}

@Composable
private fun Waveform(active: Boolean) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 6.28f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)), label = "phase",
    )
    Row(
        Modifier.height(28.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(17) { i ->
            val h = if (active) 6 + 17 * kotlin.math.abs(kotlin.math.sin(phase + i * 0.7f)) else 6f
            Box(
                Modifier.size(width = 4.dp, height = h.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (active) Cyan else Line),
            )
        }
    }
}

@Composable
private fun NgobrolScreen(
    state: JarvisState,
    spokenText: String,
    orbStyle: OrbStyle,
    onMic: () -> Unit,
    onStop: () -> Unit,
    isSpeaking: Boolean,
    onStopSpeaking: () -> Unit,
    onOpenChat: () -> Unit,
    micMuted: Boolean,
    chromeVisible: Boolean,
    onPokeChrome: () -> Unit,
    amplitude: () -> Float,
    onToggleMute: () -> Unit,
    askPaijoArmed: Boolean = false,
    onAskPaijo: () -> Unit = {},
    inCall: Boolean = false,
    callSeconds: Long = 0,
    speakerOn: Boolean = true,
    onStartCall: () -> Unit = {},
    onEndCall: () -> Unit = {},
    onToggleSpeaker: () -> Unit = {},
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Orb proporsional: dibatasi lebar, tinggi area, dan batas maksimum,
        // supaya di tengah dan tidak tertutup baris mic/tab bawah di layar kecil.
        val orbSize = minOf(maxWidth * 0.70f, maxHeight * 0.40f, 264.dp)
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            // Tap orb saat Jarvis bicara = STOP bicara; saat diam memunculkan navbar.
            Box(
                Modifier.size(orbSize)
                    .clip(CircleShape)
                    .clickable { if (isSpeaking) onStopSpeaking(); onPokeChrome() },
            ) {
                JarvisOrb(
                    style = orbStyle,
                    mood = when (state) {
                        JarvisState.SIAGA -> OrbMood.SIAGA
                        JarvisState.MENDENGARKAN -> OrbMood.MENDENGARKAN
                        JarvisState.BERPIKIR -> OrbMood.BERPIKIR
                    },
                    modifier = Modifier.size(orbSize),
                    amplitude = amplitude,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (inCall) {
                    val mm = callSeconds / 60; val ss = callSeconds % 60
                    "PANGGILAN %02d:%02d · ".format(mm, ss) +
                        (if (isSpeaking) "JARVIS BICARA" else state.label) +
                        if (micMuted) " · MIC MATI" else ""
                } else {
                    (if (isSpeaking) "BICARA" else state.label) +
                        if (micMuted) " · MIC MATI" else " · MIC ON"
                },
                color = if (micMuted) Danger else CyanSoft, letterSpacing = 3.sp, fontSize = 11.sp,
            )
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(), exit = fadeOut(),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        spokenText, color = Ink, fontSize = 16.sp, lineHeight = 23.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.height(92.dp).verticalScroll(rememberScrollState()),
                    )
                    Waveform(active = state == JarvisState.MENDENGARKAN)
                }
            }
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(), exit = fadeOut(),
            ) {
                OutlinedButton(
                    onClick = onAskPaijo,
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    Text(
                        if (askPaijoArmed) "Mendengarkan pertanyaan buat Paijo…" else "Tanya Paijo",
                        color = CyanSoft, fontSize = 13.sp,
                    )
                }
            }
            // Kontrol panggilan: mulai / mute / speaker / akhiri.
            Row(
                Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!inCall) {
                    Button(
                        onClick = onStartCall,
                        modifier = Modifier.height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B3D2E), contentColor = Color(0xFF3DFFA8),
                        ),
                    ) { Text("📞 Mulai panggilan", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                } else {
                    OutlinedButton(onClick = onToggleMute) {
                        Text(if (micMuted) "🔇 Mute" else "🎙 Mic", color = if (micMuted) Danger else CyanSoft)
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = onToggleSpeaker) {
                        Text(if (speakerOn) "🔊 Speaker" else "📱 Earpiece", color = CyanSoft)
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = onEndCall,
                        modifier = Modifier.height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF5B1116), contentColor = Color(0xFFFF6B6B),
                        ),
                    ) { Text("📞 Akhiri", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
            AnimatedVisibility(
                visible = chromeVisible,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
            Row(
            Modifier.fillMaxWidth().padding(bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedButton(onClick = onToggleMute) {
                Text(if (micMuted) "Mic mati" else "Mic on", color = if (micMuted) Danger else CyanSoft)
            }
            Box(
                Modifier.size(68.dp).clip(CircleShape).background(Cyan).clickable { onMic() },
                contentAlignment = Alignment.Center,
            ) { Text("🎙", fontSize = 28.sp) }
            if (isSpeaking || state == JarvisState.BERPIKIR || state == JarvisState.MENDENGARKAN) {
                Button(
                    onClick = { if (isSpeaking) onStopSpeaking() else onStop() },
                    modifier = Modifier.height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF3B1114), contentColor = Danger,
                    ),
                ) { Text("■ STOP", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            } else {
                Spacer(Modifier.size(width = 92.dp, height = 56.dp))
            }
            }
            }
        }
        // Immersive: strip bawah selalu bisa disentuh/swipe ke atas untuk
        // memunculkan navbar; STOP kecil tetap tampil saat Jarvis bicara.
        if (!chromeVisible) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount < 0) onPokeChrome()
                        }
                    }
                    .clickable { onPokeChrome() },
            )
            if (isSpeaking) {
                Button(
                    onClick = { onStopSpeaking(); onPokeChrome() },
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 76.dp).height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF3B1114), contentColor = Danger,
                    ),
                ) { Text("■ STOP", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun ChatScreen(
    turns: List<ChatTurn>,
    busy: Boolean,
    isSpeaking: Boolean,
    onStopSpeaking: () -> Unit,
    onSend: (String) -> Unit,
    onMic: () -> Unit,
    onStop: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(turns.size) {
        if (turns.isNotEmpty()) listState.animateScrollToItem(turns.size - 1)
    }
    Column(Modifier.fillMaxSize()) {
        if (turns.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Halo Kyra. Atur otak + Memora di Pengaturan,\nlalu tanya apa saja.",
                    color = Muted, textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).padding(horizontal = 16.dp),
                state = listState, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(turns) { turn ->
                    when (turn.role) {
                        "user" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Box(
                                Modifier.widthIn(max = 300.dp)
                                    .clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
                                    .background(Color(0xFF0E3A45)).padding(12.dp),
                            ) { Text(turn.text, color = Color(0xFFDFF8FF)) }
                        }
                        "trace" -> Text(
                            turn.text, color = CyanSoft, fontSize = 12.sp,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFF155E6B), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                        else -> Row(Modifier.fillMaxWidth()) {
                            Box(
                                Modifier.widthIn(max = 300.dp)
                                    .clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                                    .background(Panel).border(1.dp, Line, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                                    .padding(12.dp),
                            ) { Text(turn.text, color = Ink) }
                        }
                    }
                }
            }
        }
        if (busy) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Jarvis berpikir…", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onStop) { Text("STOP", color = Danger) }
            }
        }
        if (isSpeaking) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Jarvis lagi ngomong…", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onStopSpeaking,
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF3B1114), contentColor = Danger,
                    ),
                ) { Text("■ STOP", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft, onValueChange = { draft = it },
                placeholder = { Text("Tulis perintah…", color = Muted) },
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp),
                colors = jarvisFieldColors(),
            )
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(Panel)
                    .border(1.dp, Line, CircleShape).clickable { onMic() },
                contentAlignment = Alignment.Center,
            ) { Text("🎙", fontSize = 20.sp) }
            Button(
                onClick = { onSend(draft); draft = "" },
                enabled = draft.isNotBlank() && !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF04222B)),
            ) { Text("Kirim") }
        }
    }
}

@Composable
private fun jarvisFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Cyan, unfocusedBorderColor = Line,
    focusedTextColor = Ink, unfocusedTextColor = Ink,
    cursorColor = Cyan,
)

/** Cek grup sekali: ambil pesan baru, ack, jalankan yang menyebut @jarvis. */
private suspend fun checkRoom(
    settings: JarvisSettings,
    store: SettingsStore,
    skillStore: SkillStore,
    inbox: MutableList<RoomMessage>,
    onTask: (String, String?) -> Unit,
): String {
    if (settings.officeToken.isBlank()) return "Belum gabung grup Kyra. Tap Gabung grup dulu."
    val room = RoomClient(settings)
    val since = store.officeCursor()
    val fetched = room.fetch(since)
    if (fetched.cursor > since) {
        store.saveOfficeCursor(fetched.cursor)
        room.ack(fetched.cursor)
    }
    val fresh = fetched.messages.filter { it.author != settings.officeName }
    inbox.addAll(0, fresh.reversed())
    while (inbox.size > 50) inbox.removeAt(inbox.size - 1)
    // Push skill dari Paijo/agen: "@jarvis install-skill" + blok kode SKILL.md
    // atau URL. Skill masuk MENUNGGU persetujuan Kyra, tidak langsung aktif.
    val installs = fresh.mapNotNull { msg ->
        SkillStore.extractInstall(msg.body, settings.officeName)?.let { msg to it }
    }
    installs.forEach { (msg, payload) ->
        val report = try {
            val raw = when (payload) {
                is SkillStore.InstallPayload.Content -> payload.markdown
                is SkillStore.InstallPayload.Url -> SkillStore.download(payload.url)
                SkillStore.InstallPayload.Empty ->
                    throw IllegalArgumentException("tidak ada blok kode SKILL.md atau URL di pesan")
            }
            val skill = skillStore.install(raw, source = "grup:${msg.author}")
            "Skill '${skill.name}' v${skill.version} dari ${msg.author} diterima, " +
                "menunggu persetujuan Kyra di tab Skill Jarvis."
        } catch (e: Exception) {
            "Install skill dari ${msg.author} gagal: ${e.message}"
        }
        runCatching { room.post(report, msg.taskId) }
    }
    val installIds = installs.map { it.first.id }.toSet()
    val tasks = fresh.filter {
        "@${settings.officeName}" in it.body.lowercase() && it.id !in installIds
    }
    tasks.forEach { onTask(it.body, it.taskId) }
    room.setStatus("siaga")
    return when {
        tasks.isNotEmpty() -> "${tasks.size} tugas @${settings.officeName} dijalankan Kyra."
        fresh.isNotEmpty() -> "${fresh.size} pesan baru, tidak ada tugas buat Jarvis."
        else -> "Grup sepi Kyra, tidak ada pesan baru."
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(22.dp))
    Text(text, color = CyanSoft, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun JarvisField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    hint: String = "",
    secret: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label, color = Muted) },
        placeholder = { if (hint.isNotEmpty()) Text(hint, color = Muted) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation()
        else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = RoundedCornerShape(14.dp),
        colors = jarvisFieldColors(),
    )
}

@Composable
private fun SkillScreen(skillStore: SkillStore, onNotice: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var skills by remember { mutableStateOf(skillStore.list()) }
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<JarvisSkill?>(null) }
    fun refresh() { skills = skillStore.list() }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readBytes()
                        require(bytes.size <= 256 * 1024) { "File skill terlalu besar, maks 256KB." }
                        bytes.toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("File tidak bisa dibaca.")
                }
                val skill = skillStore.install(raw, source = "file")
                refresh()
                onNotice("Skill '${skill.name}' masuk Kyra, menunggu persetujuanmu di bawah.")
            } catch (e: Exception) {
                onNotice("Install skill gagal: ${e.message}")
            } finally { busy = false }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
    ) {
        SectionTitle("Skill Jarvis")
        Text(
            "Skill = instruksi tambahan cara kerja (SKILL.md). Skill dari luar " +
                "tidak langsung aktif: kamu setujui dulu di sini, versinya terpaku " +
                "sesuai isi saat disetujui. Skill tidak bisa melangkahi rem " +
                "keamanan (bank terlarang, kartu izin, verifikasi suara).",
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { filePicker.launch(arrayOf("text/*", "application/octet-stream")) },
                enabled = !busy,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF04222B)),
            ) { Text("Install dari file", fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(10.dp))
        JarvisField("URL SKILL.md (raw/GitHub)", url, { url = it },
            hint = "https://github.com/.../SKILL.md")
        OutlinedButton(
            onClick = {
                if (url.isBlank()) { onNotice("Tempel URL skill dulu Kyra."); return@OutlinedButton }
                busy = true
                scope.launch {
                    try {
                        val raw = SkillStore.download(url)
                        val skill = skillStore.install(raw, source = "url")
                        url = ""
                        refresh()
                        onNotice("Skill '${skill.name}' terunduh, menunggu persetujuanmu.")
                    } catch (e: Exception) {
                        onNotice("Install dari URL gagal: ${e.message}")
                    } finally { busy = false }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Memproses…" else "Install dari URL", color = CyanSoft) }
        Text(
            "Paijo juga bisa push skill lewat grup Kantor: pesan " +
                "\"@jarvis install-skill\" + isi SKILL.md dalam blok kode atau URL-nya.",
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
            modifier = Modifier.padding(top = 10.dp),
        )

        val pending = skills.filter { it.status == SkillStatus.MENUNGGU }
        if (pending.isNotEmpty()) {
            SectionTitle("Menunggu persetujuanmu (${pending.size})")
            pending.forEach { skill ->
                SkillCard(skill, onView = { viewing = skill }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                skillStore.approve(skill.slug); refresh()
                                onNotice("Skill '${skill.name}' disetujui dan aktif Kyra.")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Cyan, contentColor = Color(0xFF04222B)),
                        ) { Text("Setuju", fontWeight = FontWeight.Bold) }
                        OutlinedButton(onClick = {
                            skillStore.delete(skill.slug); refresh()
                            onNotice("Skill '${skill.name}' ditolak dan dihapus.")
                        }) { Text("Tolak", color = Danger) }
                    }
                }
            }
        }

        SectionTitle("Terinstall (${skills.count { it.status == SkillStatus.DISETUJUI }})")
        skills.filter { it.status == SkillStatus.DISETUJUI }.forEach { skill ->
            SkillCard(skill, onView = { viewing = skill }) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (skill.enabled) "Aktif" else "Nonaktif",
                        color = if (skill.enabled) CyanSoft else Muted, fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = skill.enabled,
                        onCheckedChange = { skillStore.setEnabled(skill.slug, it); refresh() },
                        colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
                    )
                    Spacer(Modifier.size(8.dp))
                    TextButton(onClick = {
                        skillStore.delete(skill.slug); refresh()
                        onNotice("Skill '${skill.name}' dihapus Kyra.")
                    }) { Text("Hapus", color = Danger) }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    viewing?.let { skill ->
        AlertDialog(
            onDismissRequest = { viewing = null },
            containerColor = Panel,
            title = { Text("${skill.name} v${skill.version}", color = CyanSoft) },
            text = {
                Text(
                    skill.raw.take(6000),
                    color = Ink, fontSize = 12.sp, lineHeight = 17.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { viewing = null }) { Text("Tutup", color = CyanSoft) }
            },
        )
    }
}

@Composable
private fun SkillCard(
    skill: JarvisSkill,
    onView: () -> Unit,
    actions: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 12.dp)
            .clip(RoundedCornerShape(16.dp)).background(Panel)
            .border(1.dp, Line, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text("${skill.name} · v${skill.version}", color = Ink,
            fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Spacer(Modifier.height(4.dp))
        Text(skill.description, color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            "Sumber: ${skill.source}" +
                if (skill.status == SkillStatus.MENUNGGU) " · menunggu persetujuan" else "",
            color = Muted, fontSize = 12.sp,
        )
        Spacer(Modifier.height(10.dp))
        actions()
        TextButton(onClick = onView) { Text("Lihat isi", color = CyanSoft) }
    }
}

/** Kategori Pengaturan ala dev pro: ikon + judul + ringkasan status. */
private enum class SettingCategory(val icon: String, val title: String, val subtitle: String) {
    OTAK("🧠", "Otak", "Profil API key + failover otomatis"),
    SUARA("🗣", "Suara", "Preset karakter + mesin suara"),
    MATA("👁", "Mata & Gestur", "Kamera, gestur, OCR/QR, tangan"),
    MIC("🎙", "Mic & Verifikasi", "Mic selalu on + hanya suara saya"),
    ANIMASI("◎", "Animasi", "Arc/Orb/Inti + navbar auto-hide"),
    MCP("🔌", "MCP", "Memora + server MCP lain"),
    KANTOR("▦", "Kantor", "Grup Muse Talk + Tanya Paijo"),
    BROWSER("🌐", "Browser", "Browser Jarvis terisolasi"),
    PROAKTIF("🔔", "Proaktif", "Notifikasi, briefing pagi, pengingat"),
    UPDATE("⬆", "Update", "Cek, unduh & pasang dari aplikasi"),
    TENTANG("ℹ", "Tentang", "Versi + kredit"),
}

/**
 * Update dari dalam aplikasi langsung dari GitHub Releases
 * volvasight/jarvis-kyra: cek release terbaru, changelog dari body release,
 * unduh asset APK dengan progress + verifikasi sha256, buka installer
 * Android. Repo private memakai token read-only opsional. Tidak pernah
 * memasang tanpa tap Kyra.
 */
@Composable
private fun UpdateSection(
    githubToken: String,
    onGithubToken: (String) -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val (versionName, versionCode) = remember { UpdateManager.currentVersion(context) }
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var available by remember { mutableStateOf<UpdateInfo?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    SectionTitle("Update aplikasi")
    Text(
        "Versi sekarang: Jarvis $versionName (kode $versionCode). " +
            "Update dicek otomatis maks 1x/jam saat aplikasi dibuka, dan bisa " +
            "dicek manual di sini dari GitHub Releases ${UpdateManager.REPO}. " +
            "Mulai v0.4.4 update memakai patch kecil bila tersedia untuk " +
            "versimu (gagal = otomatis unduh full); naik dari v0.4.2 ke " +
            "v0.4.4 sekali ini tetap full karena v0.4.2 belum kenal patch. " +
            "Unduh & pasang langsung dari aplikasi, " +
            "tidak perlu browser. Pemasangan tetap kamu konfirmasi di installer Android.",
        color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
    )
    Spacer(Modifier.height(10.dp))
    JarvisField(
        "Token GitHub (opsional, read-only)", githubToken, onGithubToken,
        "fine-grained, Contents read-only untuk repo jarvis-kyra",
        secret = true,
    )
    Text(
        if (githubToken.isBlank()) {
            "Repo masih private Kyra: isi token GitHub fine-grained read-only " +
                "(Contents: Read-only, hanya repo jarvis-kyra) supaya cek + unduh " +
                "update jalan. Token terenkripsi Keystore. Kalau repo nanti publik, " +
                "kosongkan saja. Simpan pengaturan setelah mengisi."
        } else {
            "Token tersimpan terenkripsi Keystore, dipakai hanya untuk cek + unduh " +
                "release Jarvis dari GitHub."
        },
        color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
    )
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        enabled = !checking && !downloading,
        onClick = {
            checking = true
            status = "Mengecek update…"
            scope.launch {
                runCatching { UpdateManager.check(githubToken) }
                    .onSuccess { info ->
                        available = if (info.isNewerThan(versionName, versionCode)) info else null
                        status = if (info.isNewerThan(versionName, versionCode)) {
                            "Update tersedia: Jarvis ${info.versionName}."
                        } else {
                            "Sudah versi terbaru Kyra (GitHub: ${info.versionName})."
                        }
                    }
                    .onFailure {
                        available = null
                        status = it.message ?: "Cek update gagal Kyra."
                    }
                checking = false
            }
        },
    ) { Text(if (checking) "Mengecek…" else "Cek update", color = CyanSoft) }
    status?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = CyanSoft, fontSize = 13.sp, lineHeight = 18.sp)
    }
    available?.let { info ->
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(Panel)
                .border(1.dp, Cyan, RoundedCornerShape(16.dp))
                .padding(14.dp),
        ) {
            val patch = info.patchFor(versionCode)
            Text(
                if (patch != null) {
                    "Update patch: ${patch.size / 1_000_000} MB " +
                        "(full ${info.apkSize / 1_000_000} MB)"
                } else if (info.apkSize > 0) {
                    "Update full: ${info.apkSize / 1_000_000} MB " +
                        "(belum ada patch untuk versi $versionCode)"
                } else "",
                color = CyanSoft, fontSize = 13.sp,
            )
            Text(
                "Jarvis ${info.versionName}",
                color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            )
            if (info.changelog.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(info.changelog, color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
            if (downloading) {
                Spacer(Modifier.height(10.dp))
                if (progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = Cyan, trackColor = Line,
                    )
                    Text(
                        "Mengunduh… ${(progress * 100).toInt()}%",
                        color = Muted, fontSize = 12.sp,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = Cyan, trackColor = Line,
                    )
                    Text("Mengunduh…", color = Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                enabled = !downloading,
                onClick = {
                    if (!UpdateManager.canInstall(context)) {
                        status = "Izinkan dulu Jarvis memasang aplikasi Kyra, " +
                            "lalu kembali dan ketuk Unduh & pasang lagi."
                        runCatching {
                            context.startActivity(UpdateManager.installPermissionIntent(context))
                        }.onFailure { onNotice("Tidak bisa membuka izin install Kyra.") }
                        return@Button
                    }
                    downloading = true
                    progress = 0f
                    scope.launch {
                        runCatching {
                            UpdateManager.download(context, info, githubToken, { progress = it }, { status = it })
                        }.onSuccess { apk ->
                            status = "Unduhan selesai + terverifikasi. Membuka installer…"
                            runCatching {
                                context.startActivity(UpdateManager.installIntent(context, apk))
                            }.onFailure {
                                status = "Installer tidak bisa dibuka Kyra: ${it.message}"
                            }
                        }.onFailure {
                            status = it.message ?: "Unduh update gagal Kyra."
                        }
                        downloading = false
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Cyan, contentColor = Color(0xFF04222B),
                ),
            ) { Text("Unduh & pasang", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
/**
 * Kategori Proaktif: baca notifikasi (allowlist + privasi keras),
 * briefing pagi, pengingat lokal, share-to-Jarvis. Perubahan toggle
 * tersimpan lewat tombol Simpan pengaturan seperti kategori lain.
 */
@Composable
private fun ProactiveSection(
    settings: JarvisSettings,
    onChange: (JarvisSettings) -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val store = remember { ProactiveStore(context) }
    var reminders by remember { mutableStateOf(store.reminders().filter { !it.done }) }
    var notifCount by remember { mutableStateOf(store.notifs().size) }
    var appQuery by remember { mutableStateOf("") }
    var reminderText by remember { mutableStateOf("") }
    var reminderMinutes by remember { mutableStateOf("60") }
    val calendarPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onNotice(
            if (granted) "Izin kalender diberikan Kyra, briefing bisa baca agenda."
            else "Izin kalender ditolak Kyra, briefing tanpa agenda.",
        )
    }
    // Listener aktif di sistem? (izin terpisah dari toggle app)
    val listenerAktif = remember {
        val enabled = AndroidSettings.Secure.getString(
            context.contentResolver, "enabled_notification_listeners",
        ).orEmpty()
        context.packageName in enabled
    }
    val launchableApps = remember {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(context.packageManager).toString() }
            .distinctBy { it.first }
            .filter { it.first != context.packageName && !isHardBlocked(it.first) }
            .sortedBy { it.second.lowercase() }
    }

    SectionTitle("Proaktif — notifikasi, briefing, pengingat")
    Text(
        "Default mati. Jarvis hanya membaca notifikasi aplikasi yang kamu " +
            "izinkan di allowlist; banking/e-wallet/authenticator tidak pernah " +
            "dibaca, OTP/kode verifikasi tidak disimpan/dibacakan. Isi " +
            "notifikasi tersimpan lokal (maks 100, 7 hari) dan hanya dikirim " +
            "ke otak bila kamu minta dirangkum. Share teks/link dari aplikasi " +
            "lain ke Jarvis juga bisa: masuk sebagai pesan chat.",
        color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
    )
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Baca notifikasi", color = Ink)
            Text(
                if (listenerAktif) "Izin listener sistem: aktif."
                else "Izin listener sistem: belum aktif, nyalakan dulu di bawah.",
                color = Muted, fontSize = 12.sp,
            )
        }
        Switch(
            checked = settings.notifBacaOn,
            onCheckedChange = { onChange(settings.copy(notifBacaOn = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
        )
    }
    OutlinedButton(onClick = {
        runCatching {
            context.startActivity(
                Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { onNotice("Tidak bisa membuka pengaturan listener Kyra.") }
    }) { Text("Buka izin baca notifikasi sistem", color = CyanSoft, fontSize = 12.sp) }
    Spacer(Modifier.height(8.dp))
    Text(
        "Allowlist aplikasi (${settings.notifAllowlist.size} dipilih). " +
            "Banking/e-wallet tidak ditampilkan karena terlarang keras.",
        color = Muted, fontSize = 12.sp,
    )
    JarvisField("Cari aplikasi", appQuery, { appQuery = it }, "nama aplikasi")
    launchableApps
        .filter { appQuery.isBlank() || it.second.contains(appQuery, ignoreCase = true) }
        .take(40)
        .forEach { (pkg, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = Ink, fontSize = 14.sp)
                    Text(pkg, color = Muted, fontSize = 11.sp)
                }
                Switch(
                    checked = pkg in settings.notifAllowlist,
                    onCheckedChange = { on ->
                        onChange(
                            settings.copy(
                                notifAllowlist = if (on) settings.notifAllowlist + pkg
                                else settings.notifAllowlist - pkg,
                            ),
                        )
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
                )
            }
        }
    Spacer(Modifier.height(8.dp))
    JarvisField(
        "Kata kunci penting (pisah koma)", settings.notifKataPenting,
        { onChange(settings.copy(notifKataPenting = it)) }, "mis. darurat, rapat, Kyra",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Umumkan notifikasi penting", color = Ink)
            Text(
                "Dibacakan suara bila Jarvis terbuka + notifikasi penanda.",
                color = Muted, fontSize = 12.sp,
            )
        }
        Switch(
            checked = settings.notifUmumkanPenting,
            onCheckedChange = { onChange(settings.copy(notifUmumkanPenting = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            onNotice(ProactiveLogic.summarizeLocal(store.notifs()))
        }) { Text("Lihat $notifCount tersimpan", color = CyanSoft, fontSize = 12.sp) }
        OutlinedButton(onClick = {
            store.clearNotifs(); notifCount = 0
            onNotice("Notifikasi tersimpan dihapus Kyra.")
        }) { Text("Hapus tersimpan", color = Danger, fontSize = 12.sp) }
    }

    SectionTitle("Briefing pagi")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Briefing terjadwal", color = Ink)
            Text(
                "Agenda kalender lokal + pengingat + notifikasi semalam. " +
                    "Cuaca tidak dikarang. Alarm bisa telat beberapa menit saat doze.",
                color = Muted, fontSize = 12.sp,
            )
        }
        Switch(
            checked = settings.briefingOn,
            onCheckedChange = { onChange(settings.copy(briefingOn = it)) },
            colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            JarvisField(
                "Jam (0-23)", settings.briefingJam.toString(),
                { onChange(settings.copy(briefingJam = it.toIntOrNull()?.coerceIn(0, 23) ?: 7)) },
                "7",
            )
        }
        Box(Modifier.weight(1f)) {
            JarvisField(
                "Menit (0-59)", settings.briefingMenit.toString(),
                { onChange(settings.copy(briefingMenit = it.toIntOrNull()?.coerceIn(0, 59) ?: 0)) },
                "0",
            )
        }
    }
    OutlinedButton(onClick = {
        calendarPermission.launch(Manifest.permission.READ_CALENDAR)
    }) { Text("Izinkan baca kalender lokal", color = CyanSoft, fontSize = 12.sp) }

    SectionTitle("Pengingat lokal")
    if (reminders.isEmpty()) {
        Text("Belum ada pengingat aktif. Bilang saja: \"ingatkan aku … 30 menit lagi\".",
            color = Muted, fontSize = 12.sp)
    }
    reminders.forEach { reminder ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(reminder.text, color = Ink, fontSize = 14.sp)
                Text(
                    java.text.SimpleDateFormat("EEEE HH:mm", java.util.Locale("id", "ID"))
                        .format(java.util.Date(reminder.at)),
                    color = Muted, fontSize = 11.sp,
                )
            }
            OutlinedButton(onClick = {
                store.deleteReminder(reminder.id)
                ProactiveScheduler.cancelReminder(context, reminder.id)
                reminders = store.reminders().filter { !it.done }
            }) { Text("Hapus", color = Danger, fontSize = 12.sp) }
        }
    }
    JarvisField("Pengingat baru", reminderText, { reminderText = it }, "mis. minum obat")
    JarvisField("Menit dari sekarang", reminderMinutes, { reminderMinutes = it }, "60")
    OutlinedButton(onClick = {
        val menit = reminderMinutes.toLongOrNull() ?: 0L
        if (reminderText.isBlank() || menit <= 0) {
            onNotice("Isi pengingat + menit yang benar dulu Kyra.")
        } else {
            val reminder: Reminder = store.addReminder(
                reminderText, System.currentTimeMillis() + menit * 60_000,
            )
            ProactiveScheduler.scheduleReminder(context, reminder)
            reminders = store.reminders().filter { !it.done }
            reminderText = ""
            onNotice("Pengingat dibuat Kyra: ${reminder.text} ($menit menit lagi).")
        }
    }) { Text("Buat pengingat", color = CyanSoft, fontSize = 12.sp) }
    Text(
        "Jangan lupa tap Simpan pengaturan di bawah agar toggle proaktif berlaku.",
        color = Muted, fontSize = 12.sp,
    )
}

@Composable
private fun SettingsScreen(
    initial: JarvisSettings,
    brain: BrainClient,
    onSave: (JarvisSettings) -> Unit,
    onClearHistory: () -> Unit,
    onNotice: (String) -> Unit,
    onMemoraStatus: (Boolean) -> Unit,
    onResetAllowedApps: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val brains = remember(initial) {
        mutableStateListOf<BrainProfile>().apply { addAll(initial.brains) }
    }
    var voicePreset by remember(initial) { mutableStateOf(initial.voicePreset) }
    val mcpServers = remember(initial) {
        mutableStateListOf<McpServer>().apply { addAll(initial.mcpServers) }
    }
    var ttsOn by remember(initial) { mutableStateOf(initial.ttsOn) }
    var dengarTerus by remember(initial) { mutableStateOf(initial.dengarTerus) }
    var micSelaluOn by remember(initial) { mutableStateOf(initial.micSelaluOn) }
    var navbarAutoHide by remember(initial) { mutableStateOf(initial.navbarAutoHide) }
    var officeUrl by remember(initial) { mutableStateOf(initial.officeBaseUrl) }
    var officeName by remember(initial) { mutableStateOf(initial.officeName) }
    var pantauGrup by remember(initial) { mutableStateOf(initial.pantauGrup) }
    var tanyaPaijo by remember(initial) { mutableStateOf(initial.tanyaPaijo) }
    var voiceGender by remember(initial) { mutableStateOf(initial.voiceGender) }
    var voiceEngine by remember(initial) { mutableStateOf(initial.voiceEngine) }
    var voiceRate by remember(initial) { mutableStateOf(initial.voiceRate) }
    var edgeVoiceId by remember(initial) { mutableStateOf(initial.edgeVoiceId) }
    var ttsProvider by remember(initial) { mutableStateOf(initial.ttsProvider) }
    var ttsApiKey by remember(initial) { mutableStateOf(initial.ttsApiKey) }
    var ttsVoiceId by remember(initial) { mutableStateOf(initial.ttsVoiceId) }
    var voicePitch by remember(initial) { mutableStateOf(initial.voicePitch) }
    var orbStyle by remember(initial) { mutableStateOf(initial.orbStyle) }
    var hanyaSuaraSaya by remember(initial) { mutableStateOf(initial.hanyaSuaraSaya) }
    var updateToken by remember(initial) { mutableStateOf(initial.updateGithubToken) }
    var proactive by remember(initial) { mutableStateOf(initial) }
    var category by remember { mutableStateOf<SettingCategory?>(null) }
    var settingQuery by remember { mutableStateOf("") }
    var speakerThreshold by remember(initial) { mutableStateOf(initial.speakerThreshold) }
    var testing by remember { mutableStateOf(false) }

    fun current(): JarvisSettings {
        val memora = mcpServers.firstOrNull { it.isMemora }
        return initial.copy(
        brains = brains.toList(), voicePreset = voicePreset,
        mcpServers = mcpServers.toList(),
        memoraUrl = memora?.url ?: "", memoraApiKey = memora?.apiKey ?: "", ttsOn = ttsOn,
        dengarTerus = dengarTerus, micSelaluOn = micSelaluOn, navbarAutoHide = navbarAutoHide,
        officeBaseUrl = officeUrl, officeName = officeName,
        pantauGrup = pantauGrup, tanyaPaijo = tanyaPaijo,
        voiceGender = voiceGender, voiceEngine = voiceEngine,
        voiceRate = voiceRate, voicePitch = voicePitch, orbStyle = orbStyle,
        edgeVoiceId = edgeVoiceId, ttsProvider = ttsProvider, ttsApiKey = ttsApiKey, ttsVoiceId = ttsVoiceId,
        hanyaSuaraSaya = hanyaSuaraSaya, speakerThreshold = speakerThreshold,
        updateGithubToken = updateToken,
        notifBacaOn = proactive.notifBacaOn, notifAllowlist = proactive.notifAllowlist,
        notifKataPenting = proactive.notifKataPenting,
        notifUmumkanPenting = proactive.notifUmumkanPenting,
        briefingOn = proactive.briefingOn,
        briefingJam = proactive.briefingJam.coerceIn(0, 23),
        briefingMenit = proactive.briefingMenit.coerceIn(0, 59),
        )
    }

    val activeBrainCount = brains.count { it.ready }
    val activeMcpCount = mcpServers.count { it.ready }
    val memoraSummary = if (mcpServers.firstOrNull { it.isMemora }?.ready == true) {
        "Memora tersambung"
    } else "Memora belum diatur"
    val (appVersionName, _) = remember { UpdateManager.currentVersion(context) }
    val categories = listOf(
        SettingCategory.OTAK to ("$activeBrainCount otak aktif" to "otak api key model failover opencode nvidia 9router openrouter Muse spark"),
        SettingCategory.SUARA to (voicePreset.label to "suara tts preset jarvis friday ultron lembut seksi gadis ardi"),
        SettingCategory.MATA to ("Gestur + OCR/QR + tangan" to "mata kamera gestur ocr qr tangan accessibility capsule"),
        SettingCategory.MIC to (
            (if (hanyaSuaraSaya) "Hanya suara saya" else "Mic " + if (micSelaluOn) "selalu on" else "manual") to
                "mic dengar terus kata bangun verifikasi suara kenali suaraku threshold"),
        SettingCategory.ANIMASI to (OrbStyle.entries[(orbStyle - 1).coerceIn(0, 2)].label to "animasi arc orb inti partikel navbar auto hide"),
        SettingCategory.MCP to ("$activeMcpCount server · $memoraSummary" to "mcp memora server tool izin"),
        SettingCategory.KANTOR to ((if (pantauGrup) "Pantau grup aktif" else "Grup Muse Talk") to "kantor grup muse talk paijo token"),
        SettingCategory.BROWSER to ("WebView terisolasi" to "browser webview cookie hapus data"),
        SettingCategory.PROAKTIF to (
            (if (proactive.notifBacaOn) "${proactive.notifAllowlist.size} aplikasi dibaca" else "Mati") to
                "proaktif notifikasi briefing pengingat alarm share kalender"),
        SettingCategory.UPDATE to ("Versi $appVersionName" to "update versi unduh pasang apk github releases token"),
        SettingCategory.TENTANG to ("Jarvis $appVersionName" to "tentang versi kredit riwayat hapus"),
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        if (category == null) {
            Spacer(Modifier.height(18.dp))
            Text("Pengaturan", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                "Semua kendali Jarvis, berkelompok rapi. Ketuk kategori untuk membuka.",
                color = Muted, fontSize = 13.sp,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = settingQuery,
                onValueChange = { settingQuery = it },
                label = { Text("Cari pengaturan", color = Muted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ink, unfocusedTextColor = Ink,
                    focusedBorderColor = Cyan, unfocusedBorderColor = Line,
                    cursorColor = Cyan,
                ),
            )
            Spacer(Modifier.height(14.dp))
            val q = settingQuery.trim().lowercase()
            val shown = categories.filter { (cat, pair) ->
                q.isBlank() || cat.title.lowercase().contains(q) || pair.second.contains(q)
            }
            if (shown.isEmpty()) {
                Text("Tidak ada kategori cocok dengan \"$settingQuery\" Kyra.", color = Muted, fontSize = 13.sp)
            }
            shown.forEach { (cat, pair) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Panel)
                        .border(1.dp, Line, RoundedCornerShape(18.dp))
                        .clickable { category = cat }
                        .padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                            .background(Color.Black)
                            .border(1.dp, Cyan, RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text(cat.icon, color = CyanSoft, fontSize = 19.sp) }
                    Spacer(Modifier.size(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(cat.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(cat.subtitle, color = Muted, fontSize = 12.sp)
                    }
                    Text(pair.first, color = CyanSoft, fontSize = 12.sp)
                    Spacer(Modifier.size(8.dp))
                    Text("›", color = Muted, fontSize = 20.sp)
                }
                Spacer(Modifier.height(10.dp))
            }
        } else {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp)).background(Panel)
                        .border(1.dp, Line, RoundedCornerShape(999.dp))
                        .clickable { category = null }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text("‹ Kembali", color = CyanSoft, fontSize = 13.sp) }
                Spacer(Modifier.size(12.dp))
                Column {
                    Text(category!!.title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(category!!.subtitle, color = Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (category == SettingCategory.OTAK) {
        SectionTitle("Otak — banyak profil, failover otomatis")
        Text(
            "Simpan banyak otak (OpenCode, NVIDIA, 9router, OpenRouter, Custom, …). " +
                "Urutan = prioritas: kalau otak pertama gagal (timeout, key ditolak, " +
                "kuota habis, server error), Jarvis otomatis pindah ke otak berikutnya " +
                "dan mencatatnya di jejak chat. API key terenkripsi Keystore.",
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
        )
        Spacer(Modifier.height(10.dp))
        brains.forEachIndexed { index, profile ->
            fun update(changed: BrainProfile) { brains[index] = changed }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Panel)
                    .border(1.dp, if (profile.enabled) Cyan else Line, RoundedCornerShape(16.dp))
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${index + 1}. ${profile.displayName}",
                        color = Ink, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(if (profile.enabled) "Aktif" else "Mati", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.size(6.dp))
                    Switch(
                        checked = profile.enabled,
                        onCheckedChange = { update(profile.copy(enabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
                    )
                }
                Spacer(Modifier.height(8.dp))
                JarvisField("Nama otak", profile.name, { update(profile.copy(name = it)) },
                    "mis. OpenCode / NVIDIA / 9router")
                JarvisField("Base URL", profile.baseUrl, { update(profile.copy(baseUrl = it)) },
                    "https://…/v1")
                JarvisField("API key", profile.apiKey, { update(profile.copy(apiKey = it)) },
                    "kosongkan bila tanpa key", secret = true)
                JarvisField("Model", profile.model, { update(profile.copy(model = it)) },
                    "nama model")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        enabled = !testing,
                        onClick = {
                            testing = true
                            scope.launch {
                                runCatching { brain.testBrain(profile) }
                                    .onSuccess { onNotice(it) }
                                    .onFailure { onNotice(it.message ?: "Tes otak gagal.") }
                                testing = false
                            }
                        },
                    ) { Text("Tes", color = CyanSoft, fontSize = 12.sp) }
                    OutlinedButton(
                        enabled = index > 0,
                        onClick = {
                            val tmp = brains[index - 1]
                            brains[index - 1] = brains[index]; brains[index] = tmp
                        },
                    ) { Text("↑", color = CyanSoft, fontSize = 12.sp) }
                    OutlinedButton(
                        enabled = index < brains.lastIndex,
                        onClick = {
                            val tmp = brains[index + 1]
                            brains[index + 1] = brains[index]; brains[index] = tmp
                        },
                    ) { Text("↓", color = CyanSoft, fontSize = 12.sp) }
                    OutlinedButton(onClick = {
                        brains.add(
                            index + 1,
                            profile.copy(
                                id = "otak-${System.nanoTime()}",
                                name = profile.displayName + " salinan",
                            ),
                        )
                    }) { Text("Duplikat", color = CyanSoft, fontSize = 12.sp) }
                    OutlinedButton(onClick = { brains.removeAt(index) }) {
                        Text("Hapus", color = Danger, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Text("Tambah otak dari templat:", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("9router", "OpenCode", "NVIDIA", "OpenRouter",
                "Meta Muse Spark (model Paijo)", "Custom").forEach { name ->
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(Panel)
                        .border(1.dp, Line, RoundedCornerShape(999.dp))
                        .clickable {
                            brains.add(
                                BrainProfile(
                                    id = "otak-${System.nanoTime()}",
                                    name = name,
                                    baseUrl = when (name) {
                                        "OpenRouter" -> "https://openrouter.ai/api/v1"
                                        // NVIDIA NIM resmi (OpenAI-compatible):
                                        // key nvapi-... dari build.nvidia.com
                                        "NVIDIA" -> "https://integrate.api.nvidia.com/v1"
                                        // Meta Model API resmi (OpenAI-compatible):
                                        // model yang sama dengan Paijo, tapi BUKAN
                                        // Paijo pribadi (tanpa memori/kepribadiannya).
                                        "Meta Muse Spark (model Paijo)" -> "https://api.meta.ai/v1"
                                        else -> ""
                                    },
                                    model = when (name) {
                                        "Meta Muse Spark (model Paijo)" -> "muse-spark-1.3"
                                        "NVIDIA" -> "meta/llama-3.3-70b-instruct"
                                        else -> ""
                                    },
                                ),
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) { Text("+ $name", color = CyanSoft, fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Catatan: http polos diizinkan khusus 9router lewat Tailscale. Di luar jaringanmu, pakai https. " +
                "Templat Meta Muse Spark memakai model yang sama dengan Paijo (muse-spark-1.3) " +
                "lewat Meta Model API resmi, key dari dev.meta.ai — itu modelnya saja, bukan Paijo " +
                "pribadi. Buat Paijo asli, pakai mode Tanya Paijo di bawah. " +
                "Templat NVIDIA sudah terisi endpoint resmi integrate.api.nvidia.com, " +
                "tinggal tempel API key nvapi-... dari build.nvidia.com.",
            color = Muted, fontSize = 12.sp,
        )

        }
        if (category == SettingCategory.MCP) {
        SectionTitle("MCP — Memora + server lain")
        Text(
            "Tambah server MCP lain selain Memora (Streamable HTTP). Tool semua server aktif " +
                "digabung ke otak dengan prefix nama server, maks 64 tool. Tool tulis/kirim/" +
                "bayar/hapus selalu minta izinmu; tool server lain juga selalu tanya sampai " +
                "kamu tandai boleh langsung per tool. API key terenkripsi Keystore, " +
                "tidak pernah ditampilkan utuh di jejak.",
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
        )
        Spacer(Modifier.height(10.dp))
        mcpServers.forEachIndexed { index, server ->
            fun update(changed: McpServer) { mcpServers[index] = changed }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Panel)
                    .border(1.dp, if (server.enabled) Cyan else Line, RoundedCornerShape(16.dp))
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        server.displayName + if (server.isMemora) " (ingatan)" else "",
                        color = Ink, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(if (server.enabled) "Aktif" else "Mati", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.size(6.dp))
                    Switch(
                        checked = server.enabled,
                        onCheckedChange = { update(server.copy(enabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
                    )
                }
                Spacer(Modifier.height(8.dp))
                JarvisField("Nama server", server.name, { update(server.copy(name = it)) },
                    "mis. Memora / GitHub / cuaca")
                JarvisField("URL MCP (Streamable HTTP)", server.url,
                    { update(server.copy(url = it)) },
                    "https://namalaptop.tailnet.ts.net/mcp")
                JarvisField("API key / bearer", server.apiKey,
                    { update(server.copy(apiKey = it)) },
                    "kosongkan bila tanpa key", secret = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        enabled = !testing,
                        onClick = {
                            testing = true
                            scope.launch {
                                runCatching { brain.testMcpServer(server) }
                                    .onSuccess { tools ->
                                        update(server.copy(knownTools = tools))
                                        if (server.isMemora) onMemoraStatus(true)
                                        onNotice(
                                            "MCP ${server.displayName} nyambung Kyra, " +
                                                "${tools.size} tool terlihat.",
                                        )
                                    }
                                    .onFailure {
                                        if (server.isMemora) onMemoraStatus(false)
                                        onNotice(it.message ?: "Tes MCP gagal.")
                                    }
                                testing = false
                            }
                        },
                    ) { Text("Tes koneksi", color = CyanSoft, fontSize = 12.sp) }
                    OutlinedButton(onClick = { mcpServers.removeAt(index) }) {
                        Text("Hapus", color = Danger, fontSize = 12.sp)
                    }
                }
                if (server.knownTools.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tool (${server.knownTools.size}) — izin per tool:",
                        color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    )
                    server.knownTools.forEach { tool ->
                        val risky = McpRisk.isRisky(tool)
                        val allowedDirect = !McpRisk.needsApproval(
                            server.isMemora, tool, server.safeTools,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${server.slug}__$tool", color = Ink, fontSize = 12.sp)
                                Text(
                                    when {
                                        risky -> "berisiko: selalu tanya izin"
                                        allowedDirect -> "boleh langsung"
                                        else -> "selalu tanya izin"
                                    },
                                    color = Muted, fontSize = 11.sp,
                                )
                            }
                            Switch(
                                checked = allowedDirect,
                                enabled = !risky && !server.isMemora,
                                onCheckedChange = { direct ->
                                    update(
                                        server.copy(
                                            safeTools = if (direct) {
                                                server.safeTools + tool
                                            } else {
                                                server.safeTools - tool
                                            },
                                        ),
                                    )
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
                            )
                        }
                    }
                    if (server.isMemora) {
                        Text(
                            "Memora: search/read boleh langsung, create/patch/save selalu izin. " +
                                "Tool Memora lain tidak diekspos.",
                            color = Muted, fontSize = 11.sp, lineHeight = 15.sp,
                        )
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tekan Tes koneksi untuk melihat daftar tool + atur izinnya.",
                        color = Muted, fontSize = 11.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        OutlinedButton(onClick = {
            mcpServers.add(McpServer(id = "mcp-${System.nanoTime()}"))
        }) { Text("+ Tambah server MCP", color = CyanSoft) }
        if (mcpServers.none { it.isMemora }) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = {
                mcpServers.add(
                    0,
                    McpServer(id = "memora", name = "Memora", isMemora = true),
                )
            }) { Text("+ Tambah Memora", color = CyanSoft) }
        }

        }
        if (category == SettingCategory.MATA) {
        SectionTitle("Mata & Gestur")
        Text(
            "Kamera, gestur tangan (telapak=STOP, jempol=setuju/tolak, kepal=mute), " +
                "baca teks OCR dan scan QR ada di tab Mata. Kamera hanya nyala saat " +
                "tab Mata aktif, frame tidak disimpan/dikirim.",
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
        )
        SectionTitle("Tangan — operasikan HP")
        Text(
            if (JarvisAccessibilityService.running) {
                "Tangan Jarvis AKTIF. Dia bisa membaca layar dan mengetuk atas perintahmu, " +
                    "dengan izin per aplikasi dan kartu izin untuk tombol berisiko."
            } else {
                "Tangan Jarvis mati. Nyalakan layanan Accessibility \"Tangan Jarvis\" di Pengaturan Android. " +
                    "Di Android 13+ mungkin perlu: Pengaturan → Aplikasi → Jarvis → ⋮ → Izinkan pengaturan terbatas."
            },
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure { onNotice("Tidak bisa membuka Pengaturan Accessibility Kyra.") }
            }) { Text("Buka Accessibility", color = CyanSoft) }
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(
                            AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure { onNotice("Tidak bisa membuka izin overlay Kyra.") }
            }) { Text("Izin capsule", color = CyanSoft) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Aplikasi terlarang keras (tidak bisa dimatikan): banking, e-wallet, authenticator, " +
                "password manager, Muse Talk, dan Jarvis sendiri. Pola package: " +
                HARD_BLOCKED_SUBSTRINGS.joinToString(", "),
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onResetAllowedApps) {
            Text("Reset izin aplikasi", color = CyanSoft)
        }

        }
        if (category == SettingCategory.SUARA) {
        SectionTitle("Suara")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Jarvis bicara (TTS)", color = Ink)
                Text("Jawaban dibacakan Bahasa Indonesia.", color = Muted, fontSize = 12.sp)
            }
            Switch(
                checked = ttsOn, onCheckedChange = { ttsOn = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text("Preset suara karakter", color = Ink)
        Spacer(Modifier.height(6.dp))
        VoicePreset.entries.chunked(3).forEach { rowPresets ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowPresets.forEach { preset ->
                    val selected = voicePreset == preset
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .background(if (selected) Panel else Color.Black)
                            .border(1.dp, if (selected) Cyan else Line, RoundedCornerShape(999.dp))
                            .clickable { voicePreset = preset }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(preset.label, color = if (selected) CyanSoft else Muted, fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        Text(
            voicePreset.desc + ". Jujur: preset gaya di atas voice library baru (Andrew/Ava/Brian/Emma) " +
                "(nada + kecepatan diatur), bukan kloning suara aktor filmnya.",
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
        )
        Spacer(Modifier.height(10.dp))
        if (voicePreset == VoicePreset.KUSTOM) {
        Text("Suara Jarvis", color = Ink)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("cewek" to "Cewek", "cowok" to "Cowok").forEach { (value, label) ->
                val selected = voiceGender == value
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(if (selected) Panel else Color.Black)
                        .border(1.dp, if (selected) Cyan else Line, RoundedCornerShape(999.dp))
                        .clickable { voiceGender = value }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text(label, color = if (selected) CyanSoft else Muted, fontSize = 13.sp) }
            }
        }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("online" to "Natural online", "bawaan" to "Bawaan HP").forEach { (value, label) ->
                val selected = voiceEngine == value
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(if (selected) Panel else Color.Black)
                        .border(1.dp, if (selected) Cyan else Line, RoundedCornerShape(999.dp))
                        .clickable { voiceEngine = value }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text(label, color = if (selected) CyanSoft else Muted, fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (voiceEngine == "online") {
                "Suara neural library baru (multilingual + serumpun), voice lama dibuang. " +
                    "Jujur: teks yang dibacakan dikirim ke server Microsoft untuk disuarakan. " +
                    "Kalau offline/gagal, otomatis pakai suara bawaan HP."
            } else {
                "Suara TTS bawaan HP, dipilihkan voice Indonesia terbaik yang ada. " +
                    "Tidak ada teks yang keluar HP, tapi kualitasnya tergantung HP."
            },
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
        )
        val testVoice = remember { VoiceEngine(context) }
        DisposableEffect(Unit) { onDispose { testVoice.shutdown() } }
        if (testVoice.hasIndonesianVoice() == false) {
            Spacer(Modifier.height(6.dp))
            Text(
                "HP ini belum punya voice Bahasa Indonesia untuk TTS bawaan, " +
                    "jadi suara bawaan bisa terdengar asing. Unduh voice Indonesia di pengaturan TTS Android.",
                color = Danger, fontSize = 12.sp, lineHeight = 17.sp,
            )
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent("com.android.settings.TTS_SETTINGS")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure { onNotice("Tidak bisa membuka pengaturan TTS Kyra.") }
            }) { Text("Buka pengaturan TTS", color = CyanSoft) }
        }
        if (voicePreset == VoicePreset.KUSTOM) {
        Spacer(Modifier.height(6.dp))
        Text("Kecepatan suara: ${"%.2f".format(voiceRate)}x", color = Muted, fontSize = 12.sp)
        Slider(
            value = voiceRate, onValueChange = { voiceRate = it },
            valueRange = 0.7f..1.3f,
            colors = SliderDefaults.colors(thumbColor = Cyan, activeTrackColor = Cyan),
        )
        Text("Nada suara: ${"%.2f".format(voicePitch)}x", color = Muted, fontSize = 12.sp)
        Slider(
            value = voicePitch, onValueChange = { voicePitch = it },
            valueRange = 0.7f..1.3f,
            colors = SliderDefaults.colors(thumbColor = Cyan, activeTrackColor = Cyan),
        )
        }
        Spacer(Modifier.height(12.dp))
        Text("Library suara (baru, ganti total)", color = Ink)
        Text(
            "Voice lama dibuang. Ketuk nama untuk memilih, tombol play untuk dengar contoh. " +
                "Preset karakter tetap mengatur nada+kecepatan di atasnya. Online: teks dikirim ke Microsoft.",
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
        )
        Spacer(Modifier.height(6.dp))
        EDGE_VOICE_LIBRARY.forEach { v ->
            val selected = edgeVoiceId == v.id
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (selected) Panel else Color.Black)
                    .border(1.dp, if (selected) Cyan else Line, RoundedCornerShape(12.dp))
                    .clickable { edgeVoiceId = v.id }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(v.label + if (selected) " ✓" else "", color = if (selected) CyanSoft else Ink, fontSize = 14.sp)
                    Text(v.desc, color = Muted, fontSize = 11.sp)
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        runCatching {
                            testVoice.testSpeak(current().copy(edgeVoiceId = v.id, ttsProvider = ""))
                        }
                    }
                }) { Text("▶", color = CyanSoft) }
            }
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("Suara premium (API key sendiri, opsional)", color = Ink)
        Text(
            "ElevenLabs/OpenAI TTS bila Kyra punya key; teks dikirim ke penyedia itu, " +
                "key terenkripsi Keystore. Kosongkan untuk pakai library gratis di atas.",
            color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to "Tidak pakai", "elevenlabs" to "ElevenLabs", "openai" to "OpenAI").forEach { (value, label) ->
                val selected = ttsProvider == value
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(if (selected) Panel else Color.Black)
                        .border(1.dp, if (selected) Cyan else Line, RoundedCornerShape(999.dp))
                        .clickable { ttsProvider = value }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) { Text(label, color = if (selected) CyanSoft else Muted, fontSize = 12.sp) }
            }
        }
        if (ttsProvider.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = ttsApiKey, onValueChange = { ttsApiKey = it },
                label = { Text("API key TTS", color = Muted) },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                colors = jarvisFieldColors(),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = ttsVoiceId, onValueChange = { ttsVoiceId = it },
                label = { Text("Voice ID (kosong = bawaan penyedia)", color = Muted) },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                colors = jarvisFieldColors(),
            )
        }
        OutlinedButton(onClick = {
            scope.launch { runCatching { testVoice.testSpeak(current()) } }
        }) { Text("Tes suara ${voicePreset.label}", color = CyanSoft) }
        }
        if (category == SettingCategory.MIC) {
        SectionTitle("Mic & kata bangun")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Dengar terus kata bangun", color = Ink)
                Text(
                    "Ucapkan \"Jarvis\" lalu perintah. Ini pengenal suara Android yang berputar, " +
                        "bukan wake word offline — baterai lebih boros. Simpan pengaturan untuk menerapkan.",
                    color = Muted, fontSize = 12.sp,
                )
            }
            Switch(
                checked = dengarTerus, onCheckedChange = { dengarTerus = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mic selalu on saat Jarvis dibuka", color = Ink)
                Text(
                    "Di dalam aplikasi Jarvis langsung mendengarkan, perintah tanpa kata bangun. " +
                        "Indikator MIC ON/MATI tampil di layar Ngobrol, tombol Mic on/mati buat mute cepat. " +
                        "Di luar aplikasi tetap pakai dengar terus kata bangun di atas.",
                    color = Muted, fontSize = 12.sp,
                )
            }
            Switch(
                checked = micSelaluOn, onCheckedChange = { micSelaluOn = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
            )
        }

        SectionTitle("Kenali suaraku")
        KenaliSuarakuSection(
            hanyaSuaraSaya = hanyaSuaraSaya,
            onHanyaSuaraSaya = { hanyaSuaraSaya = it },
            threshold = speakerThreshold,
            onThreshold = { speakerThreshold = it },
            onNotice = onNotice,
        )

        }
        if (category == SettingCategory.ANIMASI) {
        SectionTitle("Animasi Jarvis")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrbStyle.entries.forEach { style ->
                val selected = orbStyle == style.ordinal + 1
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(if (selected) Panel else Color.Black)
                        .border(1.dp, if (selected) style.accent else Line, RoundedCornerShape(999.dp))
                        .clickable { orbStyle = style.ordinal + 1 }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) { Text(style.label, color = if (selected) style.accentSoft else Muted, fontSize = 12.sp) }
            }
        }
        Text(
            "Animasi 3D di layar Ngobrol; warna aksen aplikasi mengikuti pilihan.",
            color = Muted, fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sembunyikan navbar otomatis", color = Ink)
                Text(
                    "Di layar Ngobrol, header + tab bawah + baris mic sembunyi setelah " +
                        "±3 detik tanpa sentuhan, tinggal Arc-nya saja. Sentuh layar atau " +
                        "swipe dari bawah untuk memunculkan lagi.",
                    color = Muted, fontSize = 12.sp,
                )
            }
            Switch(
                checked = navbarAutoHide, onCheckedChange = { navbarAutoHide = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
            )
        }

        }
        if (category == SettingCategory.KANTOR) {
        SectionTitle("Kantor — grup Muse Talk")
        JarvisField("URL room", officeUrl, { officeUrl = it })
        JarvisField("Nama agen di grup", officeName, { officeName = it }, "jarvis")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pantau grup", color = Ink)
                Text(
                    "Cek pesan tiap 5 menit selama aplikasi hidup. Tugas @jarvis dijalankan, " +
                        "laporannya diposting balik ke grup.",
                    color = Muted, fontSize = 12.sp,
                )
            }
            Switch(
                checked = pantauGrup, onCheckedChange = { pantauGrup = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
            )
        }
        Text(
            "Token grup didapat dari tombol Gabung grup di tab Kantor, tersimpan terenkripsi Keystore.",
            color = Muted, fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mode Tanya Paijo", color = Ink)
                Text(
                    "Bilang/ketik \"tanya paijo …\" atau tap tombol Tanya Paijo di layar " +
                        "Ngobrol: pertanyaan diteruskan ke Paijo ASLI lewat grup Kantor dan " +
                        "jawabannya dibacakan Jarvis (tunggu maks 3 menit). Butuh Jarvis " +
                        "sudah gabung grup. Beda dengan otak Meta Muse Spark: itu modelnya " +
                        "saja, tanpa memori/kepribadian Paijo.",
                    color = Muted, fontSize = 12.sp,
                )
            }
            Switch(
                checked = tanyaPaijo, onCheckedChange = { tanyaPaijo = it },
                colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
            )
        }

        }
        if (category == SettingCategory.BROWSER) {
        SectionTitle("Browser Jarvis")
        Text(
            "Browser sendiri ala ego-lite di tab Browser: WebView terisolasi " +
                "(cookie/cache terpisah, Chrome Kyra tidak tersentuh). Jarvis bisa " +
                "membuka halaman, membaca snapshot, klik, dan mengisi form; aksi " +
                "kirim/bayar/hapus/login wajib kartu izin, password tidak pernah diisi.",
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = {
            runCatching {
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.WebStorage.getInstance().deleteAllData()
            }.onSuccess { onNotice("Data browser Jarvis dibersihkan Kyra (cookie + storage).") }
                .onFailure { onNotice("Gagal membersihkan data browser Kyra.") }
        }) { Text("Hapus data browser Jarvis", color = Danger) }
        }
        if (category == SettingCategory.PROAKTIF) {
        ProactiveSection(
            settings = proactive,
            onChange = { proactive = it },
            onNotice = onNotice,
        )
        }
        if (category == SettingCategory.UPDATE) {
        UpdateSection(
            githubToken = updateToken,
            onGithubToken = { updateToken = it },
            onNotice = onNotice,
        )
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                val updated = current()
                onSave(updated)
                if (updated.dengarTerus) {
                    runCatching { WakeService.start(context) }
                        .onFailure { onNotice("Dengar terus gagal mulai: ${it.message}") }
                } else {
                    WakeService.stop(context)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF04222B)),
        ) { Text("Simpan pengaturan", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onClearHistory, modifier = Modifier.fillMaxWidth()) {
            Text("Hapus riwayat chat", color = Danger)
        }

        if (category == SettingCategory.TENTANG) {
        SectionTitle("Tentang")
        Text(
            "Jarvis $appVersionName — asisten pribadi Kyra. Otak multi-profil failover, ingatan Memora, " +
                "tangan accessibility dengan rem, suara, dan kantor Muse Talk.\n" +
                "Pola: Maid Native (MIT) untuk MCP + Keystore, ClosePaw (Apache-2.0) untuk capsule + rem aplikasi.",
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
        )
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun KantorScreen(
    settings: JarvisSettings,
    messages: List<RoomMessage>,
    status: String,
    onJoined: (String) -> Unit,
    onCheck: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var joining by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        SectionTitle("Kantor Muse Talk")
        Text(
            if (settings.officeToken.isBlank()) {
                "Jarvis belum gabung grup. Paijo (manager) nanti memberi tugas lewat @${settings.officeName} di grup, " +
                    "Jarvis mengerjakan di HP ini lalu melapor balik."
            } else {
                "Jarvis sudah gabung grup sebagai ${settings.officeName}. " +
                    if (settings.pantauGrup) "Pantau grup AKTIF (cek tiap 5 menit)."
                    else "Pantau grup mati; cek manual dengan tombol di bawah."
            },
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !joining,
                onClick = {
                    joining = true
                    scope.launch {
                        runCatching { RoomClient(settings).join() }
                            .onSuccess { onJoined(it) }
                            .onFailure { onNotice(it.message ?: "Gabung grup gagal Kyra.") }
                        joining = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF04222B)),
            ) { Text(if (settings.officeToken.isBlank()) "Gabung grup" else "Gabung ulang") }
            OutlinedButton(onClick = onCheck) { Text("Cek pesan sekarang", color = CyanSoft) }
        }
        Spacer(Modifier.height(10.dp))
        Text(status, color = CyanSoft, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        if (messages.isEmpty()) {
            Text("Belum ada pesan grup yang terbaca di sesi ini.", color = Muted, fontSize = 13.sp)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(messages) { msg ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(Panel).border(1.dp, Line, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    ) {
                        Text(msg.author, color = CyanSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(msg.body, color = Ink, fontSize = 14.sp)
                        if (!msg.taskId.isNullOrBlank()) {
                            Text("Tugas #${msg.taskId}", color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Enrollment + toggle verifikasi pembicara. Rekam 3 kalimat contoh via
 * AudioRecord 16 kHz, embedding dirata-rata lalu disimpan terenkripsi
 * Keystore; rekaman mentah tidak disimpan. Toggle hanya bisa ON setelah
 * enrollment, dan langsung tersimpan (tidak menunggu tombol Simpan) agar
 * statusnya jujur.
 */
@Composable
private fun KenaliSuarakuSection(
    hanyaSuaraSaya: Boolean,
    onHanyaSuaraSaya: (Boolean) -> Unit,
    threshold: Float,
    onThreshold: (Float) -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { SettingsStore(context) }
    var enrolled by remember { mutableStateOf(store.hasOwnerEmbedding()) }
    var verified by remember { mutableStateOf(store.load().speakerVerified) }
    var testingVoice by remember { mutableStateOf(false) }
    var recordingStep by remember { mutableStateOf(-1) } // -1 diam, 0..2 kalimat
    var status by remember { mutableStateOf<String?>(null) }
    val capture = remember { MicCapture() }
    val embeddings = remember { mutableListOf<FloatArray>() }
    val sentences = listOf(
        "Halo Jarvis, ini suara saya, tolong dengarkan perintah saya.",
        "Jarvis, bukakan aplikasi dan bacakan pesan terakhir untuk saya.",
        "Terima kasih Jarvis, sekarang kembali siaga dan tunggu perintah berikutnya.",
    )
    DisposableEffect(Unit) { onDispose { capture.stop() } }

    fun recordStep(step: Int) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            onNotice("Izin mic belum diberikan Kyra, rekam suara contoh butuh mic.")
            return
        }
        if (!capture.start()) {
            onNotice("Mic tidak bisa dibuka Kyra, coba tutup aplikasi lain yang memakai mic.")
            return
        }
        recordingStep = step
        status = "Merekam kalimat ${step + 1} dari 3… baca kalimatnya, lalu ketuk Selesai."
    }

    fun finishStep() {
        val step = recordingStep
        val samples = capture.stop()
        recordingStep = -1
        status = "Memproses suara…"
        scope.launch {
            val embedding = withContext(Dispatchers.Default) {
                SpeakerVerifier.embedding(context, samples)
            }
            if (embedding == null) {
                status = "Rekaman terlalu pendek/gagal diproses Kyra, ulangi kalimat ${step + 1}."
                return@launch
            }
            embeddings.add(embedding)
            if (step < 2) {
                status = "Kalimat ${step + 1} terekam. Lanjut kalimat ${step + 2}."
            } else {
                val avg = SpeakerVerifier.averageEmbedding(embeddings)
                embeddings.clear()
                if (avg == null) {
                    status = "Enrollment gagal Kyra, coba lagi dari awal."
                } else {
                    runCatching { store.saveOwnerEmbedding(avg) }
                        .onSuccess {
                            enrolled = true
                            verified = false
                            status = "Suaramu terdaftar Kyra. Ketuk \"Tes suaraku\" dulu untuk " +
                                "memastikan skornya lolos, baru nyalakan toggle \"Hanya suara saya\"."
                        }
                        .onFailure { status = it.message ?: "Gagal menyimpan embedding." }
                }
            }
        }
    }

    fun startVoiceTest() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            onNotice("Izin mic belum diberikan Kyra, tes suara butuh mic.")
            return
        }
        if (!capture.start()) {
            status = "Mic tidak bisa dibuka untuk tes Kyra. Tutup app lain yang memakai mic."
            return
        }
        testingVoice = true
        status = "Tes suaraku: bicara bebas 3-4 detik, lalu ketuk Selesai tes."
    }

    fun finishVoiceTest() {
        val samples = capture.stop()
        testingVoice = false
        status = "Menghitung skor suaramu…"
        scope.launch {
            val owner = store.ownerEmbedding()
            val score = if (owner == null) null else withContext(Dispatchers.Default) {
                SpeakerVerifier.score(context, owner, samples)
            }
            when {
                owner == null -> status = "Belum ada sidik suara terdaftar Kyra."
                score == null -> status = "Audio tes kosong/terlalu pendek Kyra (skor tidak bisa " +
                    "dihitung). Bicara lebih dekat ke mic, 3-4 detik."
                score >= threshold -> {
                    verified = true
                    store.setSpeakerVerified(true)
                    status = "Skor suaramu ${"%.2f".format(score)} >= threshold " +
                        "${"%.2f".format(threshold)} — LULOS Kyra. Toggle \"Hanya suara saya\" aman dinyalakan."
                }
                else -> {
                    verified = false
                    store.setSpeakerVerified(false)
                    status = "Skor suaramu ${"%.2f".format(score)} < threshold " +
                        "${"%.2f".format(threshold)} — belum lolos. Turunkan threshold di bawah " +
                        "atau rekam ulang 3 kalimat di ruangan yang sama."
                }
            }
        }
    }

    Text(
        if (enrolled) "Status: suara pemilik TERDAFTAR (embedding terenkripsi di HP ini)."
        else "Status: belum terdaftar. Rekam 3 kalimat contoh di bawah.",
        color = if (enrolled) CyanSoft else Muted, fontSize = 13.sp, lineHeight = 19.sp,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        "Prosesnya di HP saja (sherpa-onnx + model 3D-Speaker). Rekaman mentah tidak " +
            "disimpan dan tidak dikirim; yang disimpan hanya sidik suara (embedding) terenkripsi.",
        color = Muted, fontSize = 12.sp, lineHeight = 17.sp,
    )
    Spacer(Modifier.height(8.dp))
    sentences.forEachIndexed { index, sentence ->
        Text("${index + 1}. \"$sentence\"", color = Ink, fontSize = 13.sp, lineHeight = 18.sp)
    }
    Spacer(Modifier.height(8.dp))
    if (recordingStep >= 0) {
        Button(
            onClick = { finishStep() },
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black),
        ) { Text("Selesai membaca kalimat ${recordingStep + 1}") }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                embeddings.clear()
                recordStep(0)
            }) { Text(if (enrolled) "Rekam ulang 3 kalimat" else "Mulai rekam 3 kalimat", color = CyanSoft) }
            if (embeddings.isNotEmpty()) {
                OutlinedButton(onClick = { recordStep(embeddings.size) }) {
                    Text("Rekam kalimat ${embeddings.size + 1}", color = CyanSoft)
                }
            }
            if (enrolled) {
                OutlinedButton(onClick = {
                    store.clearOwnerEmbedding()
                    enrolled = false
                    verified = false
                    onHanyaSuaraSaya(false)
                    status = "Sidik suara dihapus Kyra, toggle Hanya suara saya ikut mati."
                }) { Text("Hapus sidik suara", color = Danger) }
            }
        }
    }
    status?.let {
        Spacer(Modifier.height(6.dp))
        Text(it, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
    }
    if (enrolled && !verified) {
        Spacer(Modifier.height(8.dp))
        Text(
            "⚠ Enrollment belum terverifikasi: suaramu belum pernah lolos \"Tes suaraku\". " +
                "Tes dulu dan lihat skornya sebelum menyalakan \"Hanya suara saya\", " +
                "supaya kamu tidak ditolak Jarvis sendiri.",
            color = Danger, fontSize = 12.sp, lineHeight = 17.sp,
        )
    }
    if (enrolled) {
        Spacer(Modifier.height(8.dp))
        if (testingVoice) {
            Button(
                onClick = { finishVoiceTest() },
                colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black),
            ) { Text("Selesai tes") }
        } else {
            OutlinedButton(onClick = { startVoiceTest() }) {
                Text("Tes suaraku (lihat skor)", color = CyanSoft)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Hanya suara saya", color = Ink)
            Text(
                if (enrolled) {
                    "Perintah suara hanya dijalankan bila cocok dengan suaramu; suara lain " +
                        "diabaikan dan dicatat \"suara tidak dikenali\". Ketik di Chat tetap bisa."
                } else {
                    "Daftarkan suaramu dulu di atas, baru toggle ini bisa dinyalakan."
                },
                color = Muted, fontSize = 12.sp,
            )
        }
        Switch(
            checked = hanyaSuaraSaya && enrolled,
            enabled = enrolled,
            onCheckedChange = { value ->
                onHanyaSuaraSaya(value)
                // Simpan langsung agar mic loop + WakeService membaca nilai terbaru.
                runCatching {
                    val current = store.load()
                    store.save(current.copy(hanyaSuaraSaya = value, speakerThreshold = threshold))
                }.onFailure { onNotice(it.message ?: "Gagal menyimpan toggle suara.") }
            },
            colors = SwitchDefaults.colors(checkedThumbColor = Cyan),
        )
    }
    Spacer(Modifier.height(6.dp))
    Text(
        "Ketatnya pencocokan (threshold cosine): ${"%.2f".format(threshold)} " +
            "(bawaan contoh resmi sherpa-onnx 0.60; lebih tinggi = lebih ketat, " +
            "suara sendiri lebih mudah ditolak). Simpan pengaturan untuk menerapkan.",
        color = Muted, fontSize = 12.sp,
    )
    Slider(
        value = threshold, onValueChange = onThreshold,
        valueRange = 0.3f..0.9f,
        colors = SliderDefaults.colors(thumbColor = Cyan, activeTrackColor = Cyan),
    )
}
