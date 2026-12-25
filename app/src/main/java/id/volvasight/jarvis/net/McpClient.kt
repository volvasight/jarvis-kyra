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

data class McpTool(
    val name: String,
    val description: String,
    val inputSchema: JSONObject,
    val serverId: String = "",
    val serverName: String = "",
    val serverSlug: String = "",
) {
    /** Nama yang dilihat otak: prefix server agar tidak bentrok antar MCP. */
    val exposedName: String
        get() = if (serverSlug.isBlank()) name else "${serverSlug}__$name"

    /** Bentuk function tool OpenAI-compatible. */
    fun toFunctionJson(): JSONObject = JSONObject()
        .put("type", "function")
        .put(
            "function",
            JSONObject()
                .put("name", exposedName)
                .put(
                    "description",
                    if (serverName.isBlank()) description else "[$serverName] $description",
                )
                .put("parameters", inputSchema),
        )
}

/**
 * Rem izin tool MCP, ditegakkan app bukan model:
 * - tool berisiko (heuristik nama tulis/kirim/bayar/hapus/…) SELALU kartu izin;
 * - tool Memora baca (search/read) boleh langsung, tulis selalu izin;
 * - tool server lain default selalu tanya sampai Kyra menandai aman per tool.
 */
object McpRisk {
    private val RISKY_WORDS = listOf(
        "create", "update", "delete", "remove", "send", "pay", "payment",
        "transfer", "purchase", "order", "cancel", "edit", "write", "post",
        "put", "patch", "save", "insert", "upload", "execute", "run", "shell",
        "add", "set", "move", "rename", "approve", "reject", "invite",
    )

    fun isRisky(toolName: String): Boolean {
        val parts = toolName.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        return parts.any { it in RISKY_WORDS } ||
            RISKY_WORDS.any { toolName.lowercase().contains(it) && it.length >= 6 }
    }

    fun needsApproval(isMemora: Boolean, toolName: String, safeTools: Set<String>): Boolean = when {
        isRisky(toolName) -> true
        isMemora -> toolName in MEMORA_WRITE_TOOLS
        else -> toolName !in safeTools
    }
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

    /** Semua tool dari tools/list, diberi identitas server pemiliknya. */
    fun parseTools(
        tools: JSONArray,
        serverId: String = "",
        serverName: String = "",
        serverSlug: String = "",
    ): List<McpTool> {
        val out = mutableListOf<McpTool>()
        for (i in 0 until tools.length()) {
            val t = tools.optJSONObject(i) ?: continue
            val name = t.optString("name")
            if (name.isBlank()) continue
            out.add(
                McpTool(
                    name = name,
                    description = t.optString("description", name),
                    inputSchema = t.optJSONObject("inputSchema")
                        ?: JSONObject().put("type", "object").put("properties", JSONObject()),
                    serverId = serverId, serverName = serverName, serverSlug = serverSlug,
                ),
            )
        }
        return out
    }

    /** Filter tools/list hanya yang diizinkan, urut sesuai MEMORA_ALLOWED_TOOLS. */
    fun filterAllowed(
        tools: JSONArray,
        serverId: String = "",
        serverName: String = "",
        serverSlug: String = "",
    ): List<McpTool> {
        val byName = parseTools(tools, serverId, serverName, serverSlug)
            .filter { it.name in MEMORA_ALLOWED_TOOLS }
            .associateBy { it.name }
        return MEMORA_ALLOWED_TOOLS.mapNotNull { byName[it] }
    }

    /** Schema cadangan Memora kalau tools/list gagal: cukup search/read/save. */
    fun fallbackTools(
        serverId: String = "memora",
        serverName: String = "Memora",
        serverSlug: String = "memora",
    ): List<McpTool> = listOf(
        McpTool(
            "search_memory",
            "Cari catatan di Memora (ingatan jangka panjang Kyra). Pakai sebelum menjawab soal proyek, orang, atau keputusan lama.",
            schema("query" to "kata kunci pencarian"),
            serverId, serverName, serverSlug,
        ),
        McpTool(
            "read_memory",
            "Baca isi satu catatan Memora dari path hasil search_memory.",
            schema("path" to "path catatan, mis. Proyek/MUVYN"),
            serverId, serverName, serverSlug,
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
            serverId, serverName, serverSlug,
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
 * Klien MCP Streamable HTTP generik (Memora + MCP lain Kyra):
 * initialize → notifications/initialized → tools/list / tools/call.
 * Bearer token, Mcp-Session-Id ditangkap dan dikirim balik.
 * [allowedTools] null = semua tool server diekspos; untuk Memora dibatasi
 * MEMORA_ALLOWED_TOOLS (aturan proyek). Pola dari Maid Native (MIT).
 */
class McpClient(
    private val url: String,
    private val apiKey: String,
    private val serverId: String = "",
    private val serverName: String = "MCP",
    private val serverSlug: String = "",
    private val allowedTools: Set<String>? = null,
    private val http: OkHttpClient = sharedHttp,
) {
    private var sessionId: String? = null
    private var nextId = 1
    private var initialized = false

    suspend fun listTools(): List<McpTool> {
        ensureInitialized()
        val result = request("tools/list", JSONObject())
        val tools = result.optJSONArray("tools") ?: JSONArray()
        return if (allowedTools == null) {
            McpParse.parseTools(tools, serverId, serverName, serverSlug)
        } else {
            McpParse.filterAllowed(tools, serverId, serverName, serverSlug)
                .filter { it.name in allowedTools }
        }
    }

    suspend fun listAllowedTools(): List<McpTool> = listTools()

    /** Jalankan tool, kembalikan teks hasilnya untuk model. */
    suspend fun callTool(name: String, arguments: JSONObject): String {
        if (allowedTools != null) {
            require(name in allowedTools) { "Tool $name tidak diizinkan di Jarvis." }
        }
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
            text.isNotBlank() && isError -> "$serverName error: $text"
            text.isNotBlank() -> text
            isError -> "$serverName error tanpa pesan."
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
            ?: throw McpException("$serverName menjawab kosong/tidak dikenal untuk $method.")
        response.optJSONObject("error")?.let { err ->
            throw McpException("$serverName error ${err.optInt("code")}: ${err.optString("message", "tanpa pesan")}")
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
                        401, 403 -> "$serverName menolak API key (HTTP ${response.code}). Cek key di Pengaturan."
                        502 -> "$serverName tidak terjangkau (HTTP 502). Servernya mungkin tertutup."
                        else -> "$serverName HTTP ${response.code}: ${body.take(200)}"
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
