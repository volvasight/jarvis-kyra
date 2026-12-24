package id.volvasight.jarvis.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import id.volvasight.jarvis.ui.MainActivity
import java.util.Locale

/**
 * Fase 3: dengar terus kata bangun "jarvis" memakai SpeechRecognizer Android
 * berputar. Jujur: ini BUKAN wake word offline sherpa-onnx (penyempurnaan
 * berikutnya), jadi lebih boros baterai dan butuh layanan pengenal suara HP.
 * Default mati; Kyra menyalakan di Pengaturan.
 */
class WakeService : Service() {
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var awaitingCommand = false
    @Volatile private var speaking = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIF_ID, buildNotification())
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale("id", "ID")
        }
        running = true
        handler.post { listen() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun listen() {
        if (!running || speaking) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            // Tidak ada recognizer: berhenti jujur, jangan putar kosong.
            stopSelf()
            return
        }
        val rec = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) {
                if (running && !speaking) handler.postDelayed({ listen() }, 900)
            }
            override fun onResults(results: Bundle?) {
                val heard = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                handleHeard(heard)
            }
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { rec.startListening(intent) }
            .onFailure { if (running) handler.postDelayed({ listen() }, 1500) }
    }

    private fun handleHeard(heard: String) {
        val text = heard.lowercase().trim()
        if (awaitingCommand) {
            awaitingCommand = false
            if (text.isNotBlank()) {
                // Perintah dijalankan MainActivity (di sana kartu izin + UI berada).
                val intent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_VOICE_COMMAND, heard)
                }
                startActivity(intent)
            }
            if (running) handler.postDelayed({ listen() }, 1200)
            return
        }
        val wake = listOf("hey jarvis", "hai jarvis", "hei jarvis", "jarvis")
            .firstOrNull { text.contains(it) }
        if (wake == null) {
            if (running) handler.postDelayed({ listen() }, 500)
            return
        }
        // Sisa kalimat setelah kata bangun = perintah langsung.
        val rest = text.substringAfter(wake).trim(' ', ',', '.')
        if (rest.length >= 4) {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_VOICE_COMMAND, rest)
            }
            startActivity(intent)
            if (running) handler.postDelayed({ listen() }, 1500)
        } else {
            awaitingCommand = true
            speakThenListen("Ya Kyra?")
        }
    }

    private fun speakThenListen(text: String) {
        speaking = true
        recognizer?.cancel()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis-wake")
        // Mic dijeda selama Jarvis bicara agar tidak memicu dirinya.
        handler.postDelayed({
            speaking = false
            if (running) listen()
        }, 1400)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID, "Jarvis mendengarkan", NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Jarvis mendengarkan kata bangun" },
        )
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, WakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Jarvis mendengarkan kata bangun")
            .setContentText("Ucapkan \"Jarvis\" lalu perintahmu. Ketuk untuk membuka, Matikan untuk berhenti.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Matikan", stop).build())
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_STOP = "id.volvasight.jarvis.STOP_WAKE"
        private const val CHANNEL_ID = "jarvis-wake"
        private const val NOTIF_ID = 77

        fun start(context: Context) {
            val intent = Intent(context, WakeService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeService::class.java))
        }
    }
}
