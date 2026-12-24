package id.volvasight.jarvis

import id.volvasight.jarvis.net.McpParse
import id.volvasight.jarvis.phone.isHardBlocked
import id.volvasight.jarvis.phone.isRiskyText
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpParseTest {
    @Test
    fun `sse body diekstrak dan respons dipilih dari id`() {
        val body = """
            event: message
            data: {"jsonrpc":"2.0","method":"notifications/progress","params":{}}

            data: {"jsonrpc":"2.0","id":7,"result":{"ok":true}}
        """.trimIndent()
        val objects = McpParse.extractJsonObjects(body)
        assertEquals(2, objects.size)
        val picked = McpParse.pickResponse(objects, 7)
        assertTrue(picked!!.getJSONObject("result").getBoolean("ok"))
    }

    @Test
    fun `json polos terbaca`() {
        val objects = McpParse.extractJsonObjects("""{"jsonrpc":"2.0","id":1,"result":{}}""")
        assertEquals(1, objects.size)
    }

    @Test
    fun `filter tool hanya yang diizinkan dan urut`() {
        val tools = JSONArray()
            .put(JSONObject().put("name", "delete_memory").put("description", "x"))
            .put(JSONObject().put("name", "save_memory").put("description", "simpan"))
            .put(JSONObject().put("name", "search_memory").put("description", "cari"))
        val filtered = McpParse.filterAllowed(tools)
        assertEquals(listOf("search_memory", "save_memory"), filtered.map { it.name })
    }

    @Test
    fun `hard block banking dan rumah sendiri`() {
        assertTrue(isHardBlocked("id.co.bca.mobile"))
        assertTrue(isHardBlocked("id.dana"))
        assertTrue(isHardBlocked("com.google.android.apps.authenticator2"))
        assertTrue(isHardBlocked("id.volvasight.musetalk"))
        assertTrue(isHardBlocked("id.volvasight.jarvis"))
        assertFalse(isHardBlocked("com.whatsapp"))
        assertFalse(isHardBlocked("id.volvasight.muvyn"))
    }

    @Test
    fun `tombol berisiko terdeteksi`() {
        assertTrue(isRiskyText("Kirim"))
        assertTrue(isRiskyText("Bayar sekarang"))
        assertTrue(isRiskyText("Delete"))
        assertFalse(isRiskyText("Cari"))
        assertFalse(isRiskyText("Pengaturan"))
    }
}
