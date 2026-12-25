package id.volvasight.jarvis

import id.volvasight.jarvis.ui.extractPaijoAnswer
import id.volvasight.jarvis.ui.parseAskPaijo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AskPaijoTest {
    @Test fun parsePrefix() {
        assertEquals("jadwal hari ini apa?", parseAskPaijo("tanya paijo jadwal hari ini apa?"))
        assertEquals("cek MUVYN", parseAskPaijo("Tanya Paijo: cek MUVYN"))
        assertEquals("halo", parseAskPaijo("  tanya   paijo, halo"))
    }

    @Test fun parseBukanPerintah() {
        assertNull(parseAskPaijo("tanya paijo"))
        assertNull(parseAskPaijo("paijo tanya dong"))
        assertNull(parseAskPaijo("halo jarvis"))
    }

    @Test fun extractJawaban() {
        assertEquals(
            "Siap Kyra, sudah kulihat.",
            extractPaijoAnswer("paijo", "@jarvis [jarvis-ask:abc123] Siap Kyra, sudah kulihat.", "abc123"),
        )
        assertNull(extractPaijoAnswer("sina", "[jarvis-ask:abc123] ikut jawab", "abc123"))
        assertNull(extractPaijoAnswer("paijo", "[jarvis-ask:lain] jawaban lain", "abc123"))
        assertNull(extractPaijoAnswer("paijo", "tanpa penanda", "abc123"))
    }
}
