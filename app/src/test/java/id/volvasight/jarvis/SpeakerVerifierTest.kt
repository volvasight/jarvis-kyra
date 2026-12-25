package id.volvasight.jarvis

import id.volvasight.jarvis.voice.SpeakerVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeakerVerifierTest {
    @Test fun cosineIdentikSatu() {
        val a = floatArrayOf(1f, 2f, 3f)
        assertEquals(1f, SpeakerVerifier.cosine(a, a), 0.0001f)
    }

    @Test fun cosineTegakLurusNol() {
        assertEquals(
            0f,
            SpeakerVerifier.cosine(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)),
            0.0001f,
        )
    }

    @Test fun cosineDimensiBedaNol() {
        assertEquals(0f, SpeakerVerifier.cosine(floatArrayOf(1f), floatArrayOf(1f, 2f)), 0f)
    }

    @Test fun rataRataTernormalisasi() {
        val avg = SpeakerVerifier.averageEmbedding(
            listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)),
        )!!
        assertEquals(0.7071f, avg[0], 0.001f)
        assertEquals(0.7071f, avg[1], 0.001f)
    }

    @Test fun rataRataKosongNull() {
        assertNull(SpeakerVerifier.averageEmbedding(emptyList()))
    }
}
