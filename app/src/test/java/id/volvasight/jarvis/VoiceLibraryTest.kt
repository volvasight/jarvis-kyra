package id.volvasight.jarvis

import id.volvasight.jarvis.data.EDGE_VOICE_LIBRARY
import id.volvasight.jarvis.data.VoicePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLibraryTest {
    @Test fun voiceLamaDibuang() {
        assertFalse(EDGE_VOICE_LIBRARY.any { it.id.contains("Gadis") || it.id.contains("Ardi") })
        // Otomatis + Jawa 2 + Sunda 2 + multilingual 4; suara Melayu
        // dibuang atas perintah Kyra 2026-12-25, jangan ditambah lagi.
        assertEquals(9, EDGE_VOICE_LIBRARY.size)
    }
    @Test fun presetPunyaVoiceBaru() {
        VoicePreset.entries.filter { it != VoicePreset.KUSTOM }.forEach {
            assertTrue(it.edgeVoice.isNotBlank())
            assertTrue(EDGE_VOICE_LIBRARY.any { v -> v.id == it.edgeVoice })
        }
        assertEquals("en-US-AndrewMultilingualNeural", VoicePreset.JARVIS.edgeVoice)
    }
}
