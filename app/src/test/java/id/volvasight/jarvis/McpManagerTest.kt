package id.volvasight.jarvis

import id.volvasight.jarvis.data.McpServer
import id.volvasight.jarvis.net.McpParse
import id.volvasight.jarvis.net.McpRisk
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpManagerTest {
    @Test
    fun `slug server dan prefix tool tidak bentrok`() {
        val memora = McpServer(id = "memora", name = "Memora", isMemora = true)
        val lain = McpServer(id = "x", name = "Server Lain!")
        assertEquals("memora", memora.slug)
        assertEquals("server_lain", lain.slug)
        val tools = JSONArray()
            .put(JSONObject().put("name", "search").put("description", "cari"))
        val parsed = McpParse.parseTools(tools, lain.id, lain.displayName, lain.slug)
        assertEquals("server_lain__search", parsed.single().exposedName)
        assertEquals(
            "server_lain__search",
            parsed.single().toFunctionJson()
                .getJSONObject("function").getString("name"),
        )
    }

    @Test
    fun `izin tool mcp - berisiko selalu tanya, lain default tanya`() {
        // Memora baca boleh langsung, tulis selalu izin.
        assertFalse(McpRisk.needsApproval(true, "search_memory", emptySet()))
        assertTrue(McpRisk.needsApproval(true, "save_memory", setOf("save_memory")))
        // Server lain: default tanya, boleh langsung hanya bila ditandai aman.
        assertTrue(McpRisk.needsApproval(false, "get_weather", emptySet()))
        assertFalse(McpRisk.needsApproval(false, "get_weather", setOf("get_weather")))
        // Berisiko tidak bisa ditandai aman.
        assertTrue(McpRisk.needsApproval(false, "send_message", setOf("send_message")))
        assertTrue(McpRisk.needsApproval(false, "delete_file", setOf("delete_file")))
        assertTrue(McpRisk.needsApproval(false, "pay_invoice", setOf("pay_invoice")))
    }
}
