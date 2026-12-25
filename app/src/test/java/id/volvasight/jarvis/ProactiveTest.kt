package id.volvasight.jarvis

import id.volvasight.jarvis.proactive.NotifItem
import id.volvasight.jarvis.proactive.ProactiveLogic
import id.volvasight.jarvis.proactive.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveTest {
    @Test fun defaultMatiDanAllowlistKosong() {
        assertFalse(
            ProactiveLogic.shouldStore(false, setOf("com.whatsapp"), "com.whatsapp", "Sina", "halo"),
        )
        assertFalse(
            ProactiveLogic.shouldStore(true, emptySet(), "com.whatsapp", "Sina", "halo"),
        )
        assertTrue(
            ProactiveLogic.shouldStore(true, setOf("com.whatsapp"), "com.whatsapp", "Sina", "halo"),
        )
    }

    @Test fun bankingDanOtpTidakDisimpan() {
        val allow = setOf("com.whatsapp", "id.co.bri.brimo", "com.example.app")
        assertFalse(
            ProactiveLogic.shouldStore(true, allow, "id.co.bri.brimo", "BRImo", "saldo masuk"),
        )
        assertFalse(
            ProactiveLogic.shouldStore(
                true, allow, "com.example.app", "Verifikasi", "Kode OTP kamu 123456",
            ),
        )
        assertFalse(
            ProactiveLogic.shouldStore(
                true, allow, "com.example.app", "Login", "Masukkan kode 482910 untuk masuk",
            ),
        )
        // Angka biasa tanpa konteks kode tetap boleh (harga, jam).
        assertTrue(
            ProactiveLogic.shouldStore(
                true, allow, "com.whatsapp", "Sina", "harga pecel 15000 ya",
            ),
        )
    }

    @Test fun kataPentingDanRingkas() {
        val item = NotifItem("com.whatsapp", "WhatsApp", "Sina", "rapat darurat jam 9", 1_000L)
        assertTrue(ProactiveLogic.isImportant(item, ProactiveLogic.parseKeywords("darurat, rapat")))
        assertFalse(ProactiveLogic.isImportant(item, emptyList()))
        assertTrue(ProactiveLogic.summarizeLocal(listOf(item)).contains("WhatsApp"))
        assertTrue(ProactiveLogic.summarizeLocal(emptyList()).contains("Tidak ada"))
    }

    @Test fun pruneBatasUmurDanJumlah() {
        val now = 100L * 24 * 3600 * 1000
        val old = NotifItem("a", "A", "lama", "", now - ProactiveLogic.MAX_AGE_MS - 1)
        val many = (1..150).map { NotifItem("a", "A", "n$it", "", now - it) }
        val pruned = ProactiveLogic.prune(many + old, now)
        assertEquals(ProactiveLogic.MAX_NOTIF, pruned.size)
        assertFalse(pruned.any { it.title == "lama" })
    }

    @Test fun briefingTanpaCuacaKarangan() {
        val now = System.currentTimeMillis()
        val text = ProactiveLogic.briefingText(
            now,
            listOf(NotifItem("com.whatsapp", "WhatsApp", "Sina", "halo", now - 1000)),
            listOf(Reminder("r1", "minum obat", now + 3600_000)),
            listOf("[09:00] Rapat kantor"),
        )
        assertTrue(text.contains("Rapat kantor"))
        assertTrue(text.contains("minum obat"))
        assertTrue(text.contains("WhatsApp"))
        assertFalse(text.lowercase().contains("cuaca"))
    }

    @Test fun nextBriefingSelaluKeDepan() {
        val now = System.currentTimeMillis()
        val next = ProactiveLogic.nextBriefingAt(now, 7, 0)
        assertTrue(next > now)
        assertTrue(next - now <= 24L * 3600 * 1000)
    }
}
