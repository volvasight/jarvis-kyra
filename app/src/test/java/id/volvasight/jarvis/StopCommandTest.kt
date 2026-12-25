package id.volvasight.jarvis

import id.volvasight.jarvis.ui.isStopCommand
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StopCommandTest {
    @Test
    fun kataStopPendekDikenali() {
        assertTrue(isStopCommand("stop"))
        assertTrue(isStopCommand("Diam!"))
        assertTrue(isStopCommand("berhenti Jarvis"))
        assertTrue(isStopCommand("cukup dulu"))
        assertTrue(isStopCommand("stop stop stop"))
    }

    @Test
    fun kalimatBiasaTidakTerpotong() {
        assertFalse(isStopCommand(""))
        assertFalse(isStopCommand("tolong berhenti sebentar ya Jarvis"))
        assertFalse(isStopCommand("apa itu stopwatch"))
        assertFalse(isStopCommand("diamkan notifikasi WhatsApp sekarang juga"))
        assertFalse(isStopCommand("halo Jarvis"))
    }
}
