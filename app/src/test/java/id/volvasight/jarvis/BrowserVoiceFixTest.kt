package id.volvasight.jarvis

import id.volvasight.jarvis.browser.JarvisBrowser
import id.volvasight.jarvis.voice.SpeakerVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserVoiceFixTest {
    @Test
    fun audioKosongTidakLayakVerifikasi() {
        // Kejadian HP Kyra: AudioRecord paralel bisu -> skor 0,00.
        assertFalse(SpeakerVerifier.audioUsable(FloatArray(0)))
        assertFalse(SpeakerVerifier.audioUsable(FloatArray(16000))) // senyap total
        assertFalse(SpeakerVerifier.audioUsable(FloatArray(8000) { 0.5f })) // terlalu pendek
        assertTrue(SpeakerVerifier.audioUsable(FloatArray(16000) { 0.1f }))
    }

    @Test
    fun normalizeUrlBrowser() {
        assertEquals("https://example.com", JarvisBrowser.normalizeUrl("example.com"))
        assertEquals("http://example.com/x", JarvisBrowser.normalizeUrl("http://example.com/x"))
        assertEquals(
            "https://duckduckgo.com/?q=harga%20pecel",
            JarvisBrowser.normalizeUrl("harga pecel"),
        )
        assertNull(JarvisBrowser.normalizeUrl(""))
        assertNull(JarvisBrowser.normalizeUrl("javascript:alert(1)"))
        assertNull(JarvisBrowser.normalizeUrl("file:///etc/passwd"))
    }

    @Test
    fun elemenBrowserBerisikoDanPassword() {
        val pay = JarvisBrowser.Element(1, "button", "submit", "Bayar sekarang", "")
        assertTrue(pay.risky)
        val login = JarvisBrowser.Element(2, "button", "", "Login", "")
        assertTrue(login.risky)
        val link = JarvisBrowser.Element(3, "a", "", "Baca berita", "https://example.com")
        assertFalse(link.risky)
        val pw = JarvisBrowser.Element(4, "input", "password", "Kata sandi", "")
        assertTrue(pw.isPassword)
    }
}
