package id.volvasight.jarvis.proactive

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import id.volvasight.jarvis.data.SettingsStore
import id.volvasight.jarvis.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Pembaca notifikasi Jarvis. Default mati; Kyra menyalakan izin listener
 * di Pengaturan sistem + memilih allowlist aplikasi. Saringan privasi
 * (allowlist, hard-block banking/e-wallet, OTP) di ProactiveLogic.
 */
class JarvisNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val sbn = sbn ?: return
        val settings = SettingsStore(this).load()
        val extras = sbn.notification?.extras ?: return
        val title = ProactiveLogic.clean(extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty())
        val text = ProactiveLogic.clean(
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
        )
        if (!ProactiveLogic.shouldStore(
                settings.notifBacaOn, settings.notifAllowlist, sbn.packageName, title, text,
            )
        ) return
        val label = runCatching {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(sbn.packageName, 0),
            ).toString()
        }.getOrDefault(sbn.packageName)
        val item = NotifItem(sbn.packageName, label, title, text, sbn.postTime)
        ProactiveStore(this).addNotif(item)
        // Penting + mode umumkan aktif: bacakan bila Jarvis terbuka,
        // dan tampilkan notifikasi Jarvis sendiri sebagai penanda.
        if (settings.notifUmumkanPenting &&
            ProactiveLogic.isImportant(item, ProactiveLogic.parseKeywords(settings.notifKataPenting))
        ) {
            val spoken = "Notifikasi penting dari $label: $title" +
                if (text.isNotBlank() && text != title) ". $text" else ""
            ProactiveBus.announce(spoken)
            ProactiveNotifier.post(this, "Penting · $label", "$title $text".trim(), 9101)
        }
    }
}

/** Notifikasi sistem Jarvis untuk pengingat/briefing/penting. */
object ProactiveNotifier {
    private const val CHANNEL = "jarvis-proaktif"

    fun post(context: Context, title: String, text: String, id: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Jarvis proaktif", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(id, notif) }
    }
}

/**
 * Penjadwal alarm pengingat + briefing pagi. Alarm inexact
 * (setAndAllowWhileIdle) agar tidak perlu izin exact-alarm khusus;
 * jujur: bisa telat beberapa menit saat HP doze.
 */
object ProactiveScheduler {
    const val ACTION_REMINDER = "id.volvasight.jarvis.REMINDER"
    const val ACTION_BRIEFING = "id.volvasight.jarvis.BRIEFING"
    const val EXTRA_REMINDER_ID = "reminder_id"
    private const val BRIEFING_CODE = 9200

    fun scheduleReminder(context: Context, reminder: Reminder) {
        val intent = Intent(context, ProactiveReceiver::class.java)
            .setAction(ACTION_REMINDER)
            .putExtra(EXTRA_REMINDER_ID, reminder.id)
        val pending = PendingIntent.getBroadcast(
            context, reminder.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarm(context).setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, reminder.at.coerceAtLeast(System.currentTimeMillis() + 1000), pending,
        )
    }

    fun cancelReminder(context: Context, id: String) {
        val intent = Intent(context, ProactiveReceiver::class.java).setAction(ACTION_REMINDER)
        val pending = PendingIntent.getBroadcast(
            context, id.hashCode(), intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) alarm(context).cancel(pending)
    }

    fun scheduleBriefing(context: Context) {
        val settings = SettingsStore(context).load()
        val intent = Intent(context, ProactiveReceiver::class.java).setAction(ACTION_BRIEFING)
        val pending = PendingIntent.getBroadcast(
            context, BRIEFING_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!settings.briefingOn) {
            alarm(context).cancel(pending)
            return
        }
        val at = ProactiveLogic.nextBriefingAt(
            System.currentTimeMillis(), settings.briefingJam, settings.briefingMenit,
        )
        alarm(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    /** Jadwalkan ulang semua (app dibuka / HP restart). */
    fun rescheduleAll(context: Context) {
        val now = System.currentTimeMillis()
        ProactiveStore(context).reminders()
            .filter { !it.done && it.at > now }
            .forEach { scheduleReminder(context, it) }
        scheduleBriefing(context)
    }

    private fun alarm(context: Context): AlarmManager =
        context.getSystemService(AlarmManager::class.java)
}

/** Agenda kalender lokal hari ini; kosong bila izin belum diberikan. */
object LocalCalendar {
    fun today(context: Context): List<String> {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) !=
            PackageManager.PERMISSION_GRANTED
        ) return emptyList()
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(start.timeInMillis.toString())
            .appendPath(end.timeInMillis.toString()).build()
        val out = mutableListOf<String>()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN),
                null, null, "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                val jam = SimpleDateFormat("HH:mm", Locale("id", "ID"))
                while (cursor.moveToNext() && out.size < 10) {
                    val title = cursor.getString(0).orEmpty().ifBlank { "(tanpa judul)" }
                    out.add("[${jam.format(Date(cursor.getLong(1)))}] $title")
                }
            }
        }
        return out
    }
}

/** Penerima alarm pengingat/briefing + restart HP. */
class ProactiveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED -> ProactiveScheduler.rescheduleAll(context)
            ProactiveScheduler.ACTION_REMINDER -> {
                val id = intent.getStringExtra(ProactiveScheduler.EXTRA_REMINDER_ID) ?: return
                val store = ProactiveStore(context)
                val reminder = store.reminders().firstOrNull { it.id == id } ?: return
                store.markReminderDone(id)
                ProactiveNotifier.post(context, "Pengingat Jarvis", reminder.text, id.hashCode())
                ProactiveBus.announce("Pengingat Kyra: ${reminder.text}")
            }
            ProactiveScheduler.ACTION_BRIEFING -> {
                val store = ProactiveStore(context)
                val text = ProactiveLogic.briefingText(
                    System.currentTimeMillis(), store.notifs(), store.reminders(),
                    LocalCalendar.today(context),
                )
                ProactiveNotifier.post(context, "Briefing pagi Jarvis", text, 9201)
                ProactiveBus.announce(text)
                ProactiveScheduler.scheduleBriefing(context) // besok lagi
            }
        }
    }
}
