package id.volvasight.jarvis

import id.volvasight.jarvis.data.BrainProfile
import id.volvasight.jarvis.data.JarvisSettings
import id.volvasight.jarvis.data.VoicePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiBrainVoicePresetTest {
    @Test
    fun activeBrainsHanyaYangAktifDanSiapUrutPrioritas() {
        val settings = JarvisSettings(
            brains = listOf(
                BrainProfile("1", "OpenCode", "https://a/v1", "k", "m1"),
                BrainProfile("2", "Mati", "https://b/v1", "k", "m2", enabled = false),
                BrainProfile("3", "BelumSiap", "", "", ""),
                BrainProfile("4", "NVIDIA", "https://c/v1", "k", "m4"),
            ),
        )
        assertEquals(listOf("OpenCode", "NVIDIA"), settings.activeBrains.map { it.name })
        assertTrue(settings.brainReady)
        assertFalse(JarvisSettings().brainReady)
    }

    @Test
    fun presetKarakterMenimpaGenderPitchRate() {
        val jarvis = JarvisSettings(voicePreset = VoicePreset.JARVIS, voiceGender = "cewek")
        assertEquals("cowok", jarvis.effVoiceGender)
        assertEquals(VoicePreset.JARVIS.pitch, jarvis.effVoicePitch)
        assertEquals(VoicePreset.JARVIS.rate, jarvis.effVoiceRate)
        val kustom = JarvisSettings(
            voicePreset = VoicePreset.KUSTOM, voiceGender = "cewek",
            voicePitch = 1.2f, voiceRate = 0.9f,
        )
        assertEquals("cewek", kustom.effVoiceGender)
        assertEquals(1.2f, kustom.effVoicePitch)
        assertEquals(0.9f, kustom.effVoiceRate)
    }
}
