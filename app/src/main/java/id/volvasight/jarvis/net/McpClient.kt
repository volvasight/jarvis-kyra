package id.volvasight.jarvis.net

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Tool Memora yang boleh dipakai Jarvis. Di luar daftar ini tidak pernah diekspos ke model. */
val MEMORA_ALLOWED_TOOLS = listOf(
    "search_memory", "read_memory", "create_memory", "patch_memory", "save_memory",
)

/** Tool tulis: wajib kartu izin Kyra sebelum dieksekusi. */
val MEMORA_WRITE_TOOLS = setOf("create_memory", "patch_memory", "save_memory")

data class McpTool(val name: String, val description: String, val inputSchema: JSONObject) {
    /** Bentuk function tool OpenAI-compatible. */
    fun toFunctionJson(): JSONObject = JSONObject()
        .put("type", "function")
        .put(
            "function",
            JSONObject()
                .put("name", name)
                .put("description", description)
                .put("parameters", inputSchema),
        )
}

/** Fungsi murni parsing MCP, dipisah biar bisa diunit-test tanpa Android. */
object McpParse {
    /** Ambil semua objek JSON dari body: JSON polos maupun SSE (`data: …`). */
    fun extractJsonObjects(body: String): List<JSONObject> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("{")) {
            return runCatching { listOf(JSONObject(trimmed)) }.getOrDefault(emptyList())
        }
        val out = mutableListOf<JSONObject>()
        for (line in trimmed.lineSequence()) {
            val t = line.trim()
            if (t.startsWith("data:")) {
                val payload = t.removePrefix("data:").trim()
                if (payload.isNotEmpty() && payload != "[DONE]") {
                    runCatching { JSONObject(payload) }.getOrNull()?.let { out.add(it) }
                }
            }
        }
        return out
    }

    /** Pilih respons JSON-RPC yang id-nya cocok; kalau tidak ada, ambil yang punya result/error. */
    fun pickResponse(objects: List<JSONObject>, id: Int): JSONObject? =
        objects.firstOrNull { it.optInt("id", -1) == id }
            ?: objects.firstOrNull { it.has("result") || it.has("error") }

    /** Filter tools/list hanya yang diizinkan, urut sesuai MEMORA_ALLOWED_TOOLS. */
    fun filterAllowed(tools: JSONArray): List<McpTool> {
        val byName = mutableMapOf<String, McpTool>()
        for (i in 0 until tools.length()) {
            val t = tools.optJSONObject(i) ?: continue
            val name = t.optString("name")
            if (name in MEMORA_ALLOWED_TOOLS) {
                byName[name] = McpTool(
                    name = name,
                    description = t.optString("description", name),
                    inputSchema = t.optJSONObject("inputSchema")
                        ?: JSONObject().put("type", "object").put("properties", JSONObject()),
                )
            }
        }
        return MEMORA_ALLOWED_TOOLS.mapNotNull { byName[it] }
    }

    /** Schema cadangan kalau tools/list gagal: cukup search/read/save. */
    fun fallbackTools(): List<McpTool> = listOf(
        McpTool(
            "search_memory",
            "Cari catatan di Memora (ingatan jangka panjang Kyra). Pakai sebelum menjawab soal proyek, orang, atau keputusan lama.",
            schema("query" to "kata kunci pencarian"),
        ),
        McpTool(
            "read_memory",
            "Baca isi satu catatan Memora dari path hasil search_memory.",
            schema("path" to "path catatan, mis. Proyek/MUVYN"),
        ),
        McpTool(
            "save_memory",
            "Simpan/perbarui catatan di Memora. Hanya keputusan, preferensi, fakta proyek/orang, todo penting. Jangan secret/small talk.",
            JSONObject()
                .put("type", "object")
                .put(
                    "properties",
                    JSONObject()
                        .put("path", prop("path catatan, mis. Proyek/Jarvis"))
                        .put("content", prop("isi Markdown singkat dengan [[wikilink]] dan #tag")),
                )
                .put("required", JSONArray().put("path").put("content")),
        ),
    )

    private fun prop(desc: String): JSONObject =
        JSONObject().put("type", "string").put("description", desc)

    private fun schema(vararg props: Pair<String, String>): JSONObject {
        val properties = JSONObject()
        val required = JSONArray()
        for ((name, desc) in props) {
            properties.put(name, prop(desc))
            required.put(name)
        }
        return JSONObject().put("type", "object").put("properties", properties).put("required", required)
    }
}

class McpException(message: String) : IOException(message)

/**
 * Klien MCP Streamable HTTP untuk Memora: initialize → notifications/initialized →
 * tools/list / tools/call. Bearer token, Mcp-Session-Id ditangkap dan dikirim balik.
 * Pola dari Maid Native (MIT), ditulis ulang.
 */
class McpClient(
    private val url: String,
    private val apiKey: String,
    private val http: OkHttpClient = sharedHttp,
) {
    private var sessionId: String? = null
    private var nextId = 1
    private var initialized = false

    suspend fun listAllowedTools(): List<McpTool> {
        ensureInitialized()
        val result = request("tools/list", JSONObject())
        val tools = result.optJSONArray("tools") ?: JSONArray()
        return McpParse.filterAllowed(tools)
    }

    /** Jalankan tool, kembalikan teks hasilnya untuk model. */
    suspend fun callTool(name: String, arguments: JSONObject): String {
        require(name in MEMORA_ALLOWED_TOOLS) { "Tool $name tidak diizinkan di Jarvis." }
        ensureInitialized()
        val result = request(
            "tools/call",
            JSONObject().put("name", name).put("arguments", arguments),
        )
        val content = result.optJSONArray("content")
        val text = buildString {
            if (content != null) {
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i) ?: continue
                    val t = part.optString("text")
                    if (t.isNotBlank()) {
                        if (isNotEmpty()) append("\n")
                        append(t)
                    }
                }
            }
        }
        val isError = result.optBoolean("isError", false)
        return when {
            text.isNotBlank() && isError -> "Memora error: $text"
            text.isNotBlank() -> text
            isError -> "Memora error tanpa pesan."
            else -> result.toString()
        }
    }

    private suspend fun ensureInitialized() {
        if (initialized) return
        request(
            "initialize",
            JSONObject()
                .put("protocolVersion", "2025-03-26")
                .put("capabilities", JSONObject())
                .put(
                    "clientInfo",
                    JSONObject().put("name", "jarvis-kyra").put("version", "0.1.0"),
                ),
        )
        // Notifikasi tanpa id; respons boleh kosong/202.
        runCatching { post(JSONObject().put("jsonrpc", "2.0").put("method", "notifications/initialized")) }
        initialized = true
    }

    private suspend fun request(method: String, params: JSONObject): JSONObject {
        val id = nextId++
        val message = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", method)
            .put("params", params)
        val body = post(message)
        val response = McpParse.pickResponse(McpParse.extractJsonObjects(body), id)
            ?: throw McpException("Memora menjawab kosong/tidak dikenal untuk $method.")
        response.optJSONObject("error")?.let { err ->
            throw McpException("Memora error ${err.optInt("code")}: ${err.optString("message", "tanpa pesan")}")
        }
        return response.optJSONObject("result") ?: JSONObject()
    }

    private suspend fun post(message: JSONObject): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/event-stream")
            .header("Content-Type", "application/json")
            .post(message.toString().toRequestBody(JSON_MEDIA))
        if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
        sessionId?.let { builder.header("Mcp-Session-Id", it) }
        http.newCall(builder.build()).execute().use { response ->
            response.header("Mcp-Session-Id")?.let { sessionId = it }
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw McpException(
                    when (response.code) {
                        401, 403 -> "Memora menolak API key (HTTP ${response.code}). Cek key di Pengaturan."
                        502 -> "Memora tidak terjangkau (HTTP 502). Aplikasi Memora/PowerShell di laptop mungkin tertutup."
                        else -> "Memora HTTP ${response.code}: ${body.take(200)}"
                    },
                )
            }
            body
        }
    }

    companion object {
        private val JSON_MEDIA = "application/json".toMediaType()
        val sharedHttp: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
