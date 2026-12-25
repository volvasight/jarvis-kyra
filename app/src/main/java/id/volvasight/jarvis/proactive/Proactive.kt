package id.volvasight.jarvis.proactive

import android.content.Context
import id.volvasight.jarvis.phone.isHardBlocked
import kotlinx.coroutines.flow.MutableSharedFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Satu notifikasi yang lolos saringan privasi dan disimpan lokal. */
data class NotifItem(
    val pkg: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val at: Long,
)

/** Pengingat lokal Kyra; alarm dijadwalkan ProactiveScheduler. */
data class Reminder(val id: String, val text: String, val at: Long, val done: Boolean = false)

/**
 * Pengumuman suara proaktif (notifikasi penting / pengingat / briefing)
 * untuk UI yang sedang hidup. Bila app mati, penerima alarm tetap
 * menampilkan notifikasi sistem; suara hanya saat Jarvis terbuka.
 */
object ProactiveBus {
    val announcements = MutableSharedFlow<String>(extraBufferCapacity = 16)
    fun announce(text: String) { announcements.tryEmit(text) }
}

/**
 * Logika murni proaktif — privasi keras ditegakkan di sini, bukan model:
 * - default mati + allowlist aplikasi kosong = tidak ada yang dibaca;
 * - banking/e-wallet/authenticator (hard-block tangan) tidak pernah dibaca;
 * - OTP/kode verifikasi tidak disimpan, tidak dibacakan;
 * - isi notifikasi hanya ke otak bila Kyra minta ringkasan (tool proaktif).
 */
object ProactiveLogic {
    const val MAX_NOTIF = 100
    const val MAX_AGE_MS = 7L * 24 * 3600 * 1000
    const val MAX_TEXT = 300

    private val OTP_KEYWORDS = listOf(
        "otp", "kode verifikasi", "verification code", "kode rahasia",
        "one-time", "one time password", "kode keamanan", "security code",
        "jangan bagikan", "do not share",
    )
    // Angka 4-8 digit berdiri sendiri = calon kode; hanya sensitif bila
    // konteksnya kode/verifikasi (harga/tanggal tidak ikut terbuang).
    private val CODE_PATTERN = Regex("""\b\d{4,8}\b""")
    private val CODE_CONTEXT = listOf(
        "kode", "code", "verifikasi", "verify", "otp", "pin", "password",
        "sandi", "login", "masukkan", "enter",
    )

    fun isOtp(title: String, text: String): Boolean {
        val all = "$title $text".lowercase()
        if (OTP_KEYWORDS.any { it in all }) return true
        return CODE_PATTERN.containsMatchIn(all) && CODE_CONTEXT.any { it in all }
    }

    /** Boleh disimpan/dibaca? Semua gerbang harus lolos. */
    fun shouldStore(
        enabled: Boolean,
        allowlist: Set<String>,
        pkg: String,
        title: String,
        text: String,
        ownPkg: String = "id.volvasight.jarvis",
    ): Boolean {
        if (!enabled) return false
        if (pkg == ownPkg) return false
        if (pkg !in allowlist) return false
        if (isHardBlocked(pkg)) return false
        if (title.isBlank() && text.isBlank()) return false
        if (isOtp(title, text)) return false
        return true
    }

    fun parseKeywords(raw: String): List<String> =
        raw.split(',', '\n', ';').map { it.trim().lowercase() }.filter { it.isNotBlank() }

    fun isImportant(item: NotifItem, keywords: List<String>): Boolean {
        if (keywords.isEmpty()) return false
        val all = "${item.appLabel} ${item.title} ${item.text}".lowercase()
        return keywords.any { it in all }
    }

    fun clean(value: String): String =
        value.replace(Regex("\\s+"), " ").trim().take(MAX_TEXT)

    fun prune(items: List<NotifItem>, now: Long): List<NotifItem> =
        items.filter { now - it.at in 0..MAX_AGE_MS }
            .sortedByDescending { it.at }
            .take(MAX_NOTIF)

    private fun jam(at: Long): String =
        SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date(at))

    /** Ringkasan lokal tanpa otak (untuk briefing & jawaban cepat). */
    fun summarizeLocal(items: List<NotifItem>, limit: Int = 10): String {
        if (items.isEmpty()) return "Tidak ada notifikasi tersimpan Kyra."
        val shown = items.sortedByDescending { it.at }.take(limit)
        val lines = shown.joinToString("\n") {
            "- [${jam(it.at)}] ${it.appLabel}: ${it.title}" +
                if (it.text.isNotBlank() && it.text != it.title) " — ${it.text}" else ""
        }
        val sisa = if (items.size > shown.size) "\n…dan ${items.size - shown.size} lainnya." else ""
        return "${items.size} notifikasi terakhir:\n$lines$sisa"
    }

    /**
     * Teks briefing pagi dari data lokal saja. Cuaca TIDAK dikarang:
     * hanya disebut bila Kyra punya tool MCP cuaca dan memintanya ke otak.
     */
    fun briefingText(
        now: Long,
        notifs: List<NotifItem>,
        reminders: List<Reminder>,
        calendarToday: List<String>,
    ): String {
        val tanggal = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID")).format(Date(now))
        val sb = StringBuilder("Selamat pagi Kyra. Briefing $tanggal.\n")
        val dayStart = now - (now % 86_400_000L) // kira-kira; cukup untuk label hari ini
        val todayReminders = reminders.filter { !it.done && it.at >= dayStart }
            .sortedBy { it.at }
        if (calendarToday.isNotEmpty()) {
            sb.append("Agenda hari ini:\n")
            calendarToday.forEach { sb.append("- $it\n") }
        } else {
            sb.append("Agenda kalender hari ini kosong atau belum diizinkan dibaca.\n")
        }
        if (todayReminders.isNotEmpty()) {
            sb.append("Pengingat:\n")
            todayReminders.forEach { sb.append("- [${jam(it.at)}] ${it.text}\n") }
        }
        val recent = notifs.filter { now - it.at < 24L * 3600 * 1000 }
        sb.append(
            if (recent.isEmpty()) "Tidak ada notifikasi baru semalam."
            else "Notifikasi semalam: ${recent.size}. " +
                recent.sortedByDescending { it.at }.take(5)
                    .joinToString("; ") { "${it.appLabel}: ${it.title}" } + "."
        )
        return sb.toString().trim()
    }

    /** Epoch briefing berikutnya (hari ini bila belum lewat, selain itu besok). */
    fun nextBriefingAt(now: Long, hour: Int, minute: Int): Long {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(java.util.Calendar.MINUTE, minute.coerceIn(0, 59))
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now) cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }
}

/**
 * Penyimpanan lokal proaktif (filesDir/proactive.json). Isi notifikasi
 * tidak pernah keluar HP kecuali Kyra minta ringkasan ke otak.
 */
class ProactiveStore(context: Context) {
    private val file = File(context.filesDir, "proactive.json")

    @Synchronized
    fun notifs(): List<NotifItem> = read().first

    @Synchronized
    fun addNotif(item: NotifItem) {
        val (notifs, reminders) = read()
        write(ProactiveLogic.prune(notifs + item, System.currentTimeMillis()), reminders)
    }

    @Synchronized
    fun clearNotifs() {
        val (_, reminders) = read()
        write(emptyList(), reminders)
    }

    @Synchronized
    fun reminders(): List<Reminder> = read().second.sortedBy { it.at }

    @Synchronized
    fun addReminder(text: String, at: Long): Reminder {
        val (notifs, reminders) = read()
        val reminder = Reminder("r-${System.nanoTime()}", text.trim(), at)
        write(notifs, reminders + reminder)
        return reminder
    }

    @Synchronized
    fun deleteReminder(id: String): Boolean {
        val (notifs, reminders) = read()
        val kept = reminders.filterNot { it.id == id }
        if (kept.size == reminders.size) return false
        write(notifs, kept)
        return true
    }

    @Synchronized
    fun markReminderDone(id: String) {
        val (notifs, reminders) = read()
        write(notifs, reminders.map { if (it.id == id) it.copy(done = true) else it })
    }

    private fun read(): Pair<List<NotifItem>, List<Reminder>> {
        if (!file.exists()) return emptyList<NotifItem>() to emptyList()
        return runCatching {
            val root = JSONObject(file.readText())
            val nArr = root.optJSONArray("notifs") ?: JSONArray()
            val notifs = List(nArr.length()) { i ->
                val o = nArr.getJSONObject(i)
                NotifItem(
                    o.optString("pkg"), o.optString("app"),
                    o.optString("title"), o.optString("text"), o.optLong("at"),
                )
            }
            val rArr = root.optJSONArray("reminders") ?: JSONArray()
            val reminders = List(rArr.length()) { i ->
                val o = rArr.getJSONObject(i)
                Reminder(
                    o.optString("id"), o.optString("text"),
                    o.optLong("at"), o.optBoolean("done", false),
                )
            }
            ProactiveLogic.prune(notifs, System.currentTimeMillis()) to reminders
        }.getOrDefault(emptyList<NotifItem>() to emptyList())
    }

    private fun write(notifs: List<NotifItem>, reminders: List<Reminder>) {
        val root = JSONObject()
            .put("notifs", JSONArray().apply {
                notifs.forEach {
                    put(JSONObject().put("pkg", it.pkg).put("app", it.appLabel)
                        .put("title", it.title).put("text", it.text).put("at", it.at))
                }
            })
            .put("reminders", JSONArray().apply {
                reminders.forEach {
                    put(JSONObject().put("id", it.id).put("text", it.text)
                        .put("at", it.at).put("done", it.done))
                }
            })
        file.writeText(root.toString())
    }
}
