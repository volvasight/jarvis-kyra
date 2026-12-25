package id.volvasight.jarvis.ui

import android.Manifest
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import id.volvasight.jarvis.data.BrainPreset
import id.volvasight.jarvis.data.HistoryStore
import id.volvasight.jarvis.data.JarvisSettings
import id.volvasight.jarvis.data.SecretCipher
import id.volvasight.jarvis.data.SettingsStore
import id.volvasight.jarvis.net.BrainClient
import id.volvasight.jarvis.net.BrainEvent
import id.volvasight.jarvis.net.AppApproval
import id.volvasight.jarvis.net.ChatTurn
import id.volvasight.jarvis.net.PhoneGuard
import id.volvasight.jarvis.net.RoomClient
import id.volvasight.jarvis.net.RoomMessage
import id.volvasight.jarvis.phone.Capsule
import id.volvasight.jarvis.phone.HARD_BLOCKED_SUBSTRINGS
import id.volvasight.jarvis.phone.JarvisAccessibilityService
import id.volvasight.jarvis.voice.VoiceEngine
import id.volvasight.jarvis.voice.WakeService
import android.provider.Settings as AndroidSettings
import android.net.Uri
import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject

// Aksen UI mengikuti gaya animasi pilihan Kyra (di-set di JarvisApp).
private var Cyan by mutableStateOf(Color(0xFFFF8A00))
private var CyanSoft by mutableStateOf(Color(0xFFFFC46B))
private val Ink = Color(0xFFE6FBFF)
private val Muted = Color(0xFF7D97A1)
private val Panel = Color(0xFF10181C)
private val Line = Color(0xFF1D2B31)
private val Danger = Color(0xFFFCA5A5)

enum class JarvisTab(val label: String) { NGOBROL("Ngobrol"), CHAT("Chat"), KANTOR("Kantor"), ATUR("Pengaturan") }
enum class JarvisState(val label: String) {
    SIAGA("SIAGA"), MENDENGARKAN("MENDENGARKAN"), BERPIKIR("BERPIKIR"),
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_VOICE_COMMAND)?.let { voiceCommand.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voiceCommand.value = intent?.getStringExtra(EXTRA_VOICE_COMMAND)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Cyan, background = Color.Black, surface = Panel,
                    onBackground = Ink, onSurface = Ink,
                ),
            ) { JarvisApp(voiceCommand.value) { voiceCommand.value = null } }
        }
    }
}

@Composable
private fun JarvisApp(voiceCommand: String?, onVoiceConsumed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsStore = remember { SettingsStore(context) }
    val historyStore = remember { HistoryStore(context) }
    val brain = remember { BrainClient() }

    var settings by remember { mutableStateOf(settingsStore.load()) }
    var tab by remember { mutableStateOf(JarvisTab.NGOBROL) }
    var state by remember { mutableStateOf(JarvisState.SIAGA) }
    var spokenText by remember { mutableStateOf("Halo Kyra.") }
    var memoraOk by remember { mutableStateOf<Boolean?>(null) }
    var pendingApproval by remember { mutableStateOf<PendingApproval?>(null) }
    var pendingApp by remember { mutableStateOf<PendingAppApproval?>(null) }
    var pendingRisky by remember { mutableStateOf<PendingRisky?>(null) }
    var stopped by remember { mutableStateOf(false) }
    val roomMessages = remember { mutableStateListOf<RoomMessage>() }
    var roomStatus by remember { mutableStateOf("Belum dicek.") }
    var notice by remember { mutableStateOf<String?>(null) }
    val turns = remember { mutableStateListOf<ChatTurn>().apply { addAll(historyStore.load()) } }
    var sendJob by remember { mutableStateOf<Job?>(null) }
    val orbStyle = OrbStyle.entries[(settings.orbStyle - 1).coerceIn(0, 2)]
    Cyan = orbStyle.accent
    CyanSoft = orbStyle.accentSoft

    // --- Suara: natural online (Edge neural) / bawaan HP, cewek-cowok ---
    val voice = remember { VoiceEngine(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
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

    fun send(raw: String, onDone: ((String) -> Unit)? = null) {
        val text = raw.trim()
        if (text.isEmpty() || sendJob?.isActive == true) return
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

    fun stopAll() {
        stopped = true
        sendJob?.cancel()
        sendJob = null
        pendingApproval?.deferred?.complete(false)
        pendingApp?.deferred?.complete(AppApproval.TOLAK)
        pendingRisky?.deferred?.complete(false)
        scope.launch { Capsule.hide(context) }
        voice.stop()
        state = JarvisState.SIAGA
        spokenText = "Berhenti Kyra."
    }

    // --- SpeechRecognizer id-ID ---
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    DisposableEffect(Unit) {
        onDispose { recognizer?.destroy() }
    }
    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            notice = "HP ini tidak punya layanan pengenal suara Kyra. Ketik saja di Chat ya."
            return
        }
        val rec = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { state = JarvisState.MENDENGARKAN }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                state = JarvisState.SIAGA
                spokenText = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Tidak kedengaran jelas Kyra, coba lagi."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Sepi Kyra, aku siaga lagi."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mic belum diberikan Kyra."
                    else -> "Pengenal suara error ($error) Kyra."
                }
            }
            override fun onResults(results: Bundle?) {
                val heard = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                state = JarvisState.SIAGA
                if (heard.isNotBlank()) send(heard) else spokenText = "Tidak kedengaran Kyra."
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val heard = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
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
            runCatching { checkRoom(settings, settingsStore, roomMessages) { msg, taskId ->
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
            NavigationBar(containerColor = Color.Black) {
                JarvisTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Text(when (item) {
                            JarvisTab.NGOBROL -> "◎"; JarvisTab.CHAT -> "☰"
                            JarvisTab.KANTOR -> "▦"; JarvisTab.ATUR -> "⚙"
                        }, color = if (tab == item) Cyan else Muted) },
                        label = { Text(item.label, fontSize = 12.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = CyanSoft, unselectedTextColor = Muted,
                            indicatorColor = Color(0xFF0E2A33),
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().background(Color.Black).padding(padding)) {
            StatusHeader(settings, memoraOk)
            Box(Modifier.weight(1f)) {
                when (tab) {
                    JarvisTab.NGOBROL -> NgobrolScreen(
                        state = state, spokenText = spokenText, orbStyle = orbStyle,
                        onMic = { micTapped() }, onStop = { stopAll() },
                        onOpenChat = { tab = JarvisTab.CHAT },
                        onOrbStyle = { style ->
                            val updated = settings.copy(orbStyle = style.ordinal + 1)
                            runCatching { settingsStore.save(updated); settings = settingsStore.load() }
                        },
                    )
                    JarvisTab.CHAT -> ChatScreen(
                        turns = turns, busy = state == JarvisState.BERPIKIR,
                        onSend = { send(it) }, onMic = { micTapped() }, onStop = { stopAll() },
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
                                runCatching { checkRoom(settings, settingsStore, roomMessages) { msg, taskId ->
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
                    JarvisTab.ATUR -> SettingsScreen(
                        initial = settings, brain = brain,
                        onSave = { updated ->
                            try {
                                settingsStore.save(updated)
                                settings = settingsStore.load()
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
                    Text("Jarvis mau menulis ke Memora (${pending.tool}):", color = Ink)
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
        Text("JARVIS", color = Ink, fontWeight = FontWeight.Bold, letterSpacing = 3.sp, fontSize = 15.sp)
        Spacer(Modifier.weight(1f))
        val brainLabel = if (settings.brainReady) settings.preset.label else "otak belum diatur"
        val memoraLabel = when {
            !settings.memoraReady -> "Memora belum diatur"
            memoraOk == true -> "Memora tersambung"
            memoraOk == false -> "Memora tidak terjangkau"
            else -> "Memora siap"
        }
        Text(
            "$brainLabel · $memoraLabel",
            color = if (memoraOk == false) Danger else Muted, fontSize = 12.sp,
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
        Modifier.height(36.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(17) { i ->
            val h = if (active) 8 + 22 * kotlin.math.abs(kotlin.math.sin(phase + i * 0.7f)) else 6f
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
    onOpenChat: () -> Unit,
    onOrbStyle: (OrbStyle) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        JarvisOrb(
            style = orbStyle,
            mood = when (state) {
                JarvisState.SIAGA -> OrbMood.SIAGA
                JarvisState.MENDENGARKAN -> OrbMood.MENDENGARKAN
                JarvisState.BERPIKIR -> OrbMood.BERPIKIR
            },
            modifier = Modifier.size(272.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrbStyle.entries.forEach { style ->
                val selected = style == orbStyle
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(if (selected) Panel else Color.Black)
                        .border(1.dp, if (selected) style.accent else Line, RoundedCornerShape(999.dp))
                        .clickable { onOrbStyle(style) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) { Text(style.label, color = if (selected) style.accentSoft else Muted, fontSize = 12.sp) }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(state.label, color = CyanSoft, letterSpacing = 5.sp, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        Text(
            spokenText, color = Ink, fontSize = 19.sp, lineHeight = 27.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.height(120.dp).verticalScroll(rememberScrollState()),
        )
        Waveform(active = state == JarvisState.MENDENGARKAN)
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().padding(bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedButton(onClick = onOpenChat) { Text("Chat", color = Muted) }
            Box(
                Modifier.size(68.dp).clip(CircleShape).background(Cyan).clickable { onMic() },
                contentAlignment = Alignment.Center,
            ) { Text("🎙", fontSize = 28.sp) }
            if (state == JarvisState.BERPIKIR || state == JarvisState.MENDENGARKAN) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF3B1114), contentColor = Danger,
                    ),
                ) { Text("STOP") }
            } else {
                Spacer(Modifier.size(width = 76.dp, height = 40.dp))
            }
        }
    }
}

@Composable
private fun ChatScreen(
    turns: List<ChatTurn>,
    busy: Boolean,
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
    val tasks = fresh.filter { "@${settings.officeName}" in it.body.lowercase() }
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
    var preset by remember(initial) { mutableStateOf(initial.preset) }
    var baseUrl by remember(initial) { mutableStateOf(initial.baseUrl) }
    var brainKey by remember(initial) { mutableStateOf(initial.brainApiKey) }
    var model by remember(initial) { mutableStateOf(initial.model) }
    var memoraUrl by remember(initial) { mutableStateOf(initial.memoraUrl) }
    var memoraKey by remember(initial) { mutableStateOf(initial.memoraApiKey) }
    var ttsOn by remember(initial) { mutableStateOf(initial.ttsOn) }
    var dengarTerus by remember(initial) { mutableStateOf(initial.dengarTerus) }
    var officeUrl by remember(initial) { mutableStateOf(initial.officeBaseUrl) }
    var officeName by remember(initial) { mutableStateOf(initial.officeName) }
    var pantauGrup by remember(initial) { mutableStateOf(initial.pantauGrup) }
    var voiceGender by remember(initial) { mutableStateOf(initial.voiceGender) }
    var voiceEngine by remember(initial) { mutableStateOf(initial.voiceEngine) }
    var voiceRate by remember(initial) { mutableStateOf(initial.voiceRate) }
    var voicePitch by remember(initial) { mutableStateOf(initial.voicePitch) }
    var orbStyle by remember(initial) { mutableStateOf(initial.orbStyle) }
    var testing by remember { mutableStateOf(false) }

    fun current() = initial.copy(
        preset = preset, baseUrl = baseUrl, brainApiKey = brainKey, model = model,
        memoraUrl = memoraUrl, memoraApiKey = memoraKey, ttsOn = ttsOn,
        dengarTerus = dengarTerus, officeBaseUrl = officeUrl, officeName = officeName,
        pantauGrup = pantauGrup,
        voiceGender = voiceGender, voiceEngine = voiceEngine,
        voiceRate = voiceRate, voicePitch = voicePitch, orbStyle = orbStyle,
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        SectionTitle("Otak")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrainPreset.entries.forEach { p ->
                val selected = preset == p
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(if (selected) Color(0xFF0E2A33) else Panel)
                        .border(1.dp, if (selected) Cyan else Line, RoundedCornerShape(999.dp))
                        .clickable {
                            preset = p
                            if (p.defaultBaseUrl.isNotEmpty()) baseUrl = p.defaultBaseUrl
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text(p.label, color = if (selected) CyanSoft else Muted, fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        JarvisField("Base URL", baseUrl, { baseUrl = it }, preset.baseHint)
        JarvisField("API key otak", brainKey, { brainKey = it }, "kosongkan bila 9router tanpa key", secret = true)
        JarvisField("Model", model, { model = it }, preset.modelHint)
        Text(
            "Catatan: http polos diizinkan khusus 9router lewat Tailscale. Di luar jaringanmu, pakai https.",
            color = Muted, fontSize = 12.sp,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            enabled = !testing,
            onClick = {
                testing = true
                scope.launch {
                    runCatching { brain.testBrain(current()) }
                        .onSuccess { onNotice(it) }
                        .onFailure { onNotice(it.message ?: "Tes otak gagal.") }
                    testing = false
                }
            },
        ) { Text("Tes koneksi otak", color = CyanSoft) }

        SectionTitle("Ingatan — Memora")
        JarvisField("URL MCP Memora", memoraUrl, { memoraUrl = it }, "https://namalaptop.tailnet.ts.net/mcp")
        JarvisField("API key Memora", memoraKey, { memoraKey = it }, secret = true)
        OutlinedButton(
            enabled = !testing,
            onClick = {
                testing = true
                scope.launch {
                    runCatching { brain.testMemora(current()) }
                        .onSuccess { onMemoraStatus(true); onNotice(it) }
                        .onFailure { onMemoraStatus(false); onNotice(it.message ?: "Tes Memora gagal.") }
                    testing = false
                }
            },
        ) { Text("Tes Memora", color = CyanSoft) }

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
                "Suara neural Indonesia (Gadis/Ardi) yang luwes, bukan robot. " +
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
        OutlinedButton(onClick = {
            scope.launch { runCatching { testVoice.testSpeak(current()) } }
        }) { Text("Tes suara", color = CyanSoft) }
        Spacer(Modifier.height(12.dp))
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
            "Animasi 3D di layar Ngobrol; warna aksen aplikasi mengikuti pilihan. " +
                "Bisa juga diganti cepat dari chip di bawah animasinya.",
            color = Muted, fontSize = 12.sp,
        )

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

        SectionTitle("Tentang")
        Text(
            "Jarvis 0.1.0 — asisten pribadi Kyra. Otak 9router/API key, ingatan Memora, " +
                "tangan accessibility dengan rem, suara, dan kantor Muse Talk.\n" +
                "Pola: Maid Native (MIT) untuk MCP + Keystore, ClosePaw (Apache-2.0) untuk capsule + rem aplikasi.",
            color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
        )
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
