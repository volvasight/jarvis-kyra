package id.volvasight.jarvis.net

import id.volvasight.jarvis.data.JarvisSettings
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class RoomMessage(
    val id: Long,
    val author: String,
    val body: String,
    val taskId: String?,
)

data class RoomFetch(val messages: List<RoomMessage>, val cursor: Long)

class RoomException(message: String) : IOException(message)

/**
 * Klien grup Muse Talk (Cloudflare room). API sama dengan bridge-cf.py:
 * join, messages?since, ack, post message, tasks, report, status.
 * Token agen disimpan terenkripsi Keystore lewat Settings; tidak ada token hardcode.
 */
class RoomClient(
    private val settings: JarvisSettings,
    private val http: OkHttpClient = McpClient.sharedHttp,
) {
    private val base = settings.officeBaseUrl.trimEnd('/')

    /** Gabung grup dengan nama agen, kembalikan token untuk disimpan Kyra/Jarvis. */
    suspend fun join(): String {
        val out = call("POST", "/api/join", JSONObject().put("name", settings.officeName), auth = false)
        return out.optString("token").ifBlank {
            throw RoomException("Join tidak mengembalikan token: ${out.toString().take(200)}")
        }
    }

    suspend fun fetch(since: Long, limit: Int = 100): RoomFetch {
        val out = call("GET", "/api/messages?since=$since&limit=$limit", null)
        val arr = out.optJSONArray("messages")
        val messages = mutableListOf<RoomMessage>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                messages.add(
                    RoomMessage(
                        id = m.optLong("id", m.optLong("seq", 0)),
                        author = m.optString("author", m.optString("name", "?")),
                        body = m.optString("body", m.optString("text", "")),
                        taskId = m.optString("task_id").ifBlank { null },
                    ),
                )
            }
        }
        return RoomFetch(messages, out.optLong("cursor", since))
    }

    suspend fun ack(cursor: Long) {
        runCatching { call("POST", "/api/ack", JSONObject().put("cursor", cursor)) }
    }

    suspend fun post(body: String, taskId: String? = null) {
        val payload = JSONObject().put("body", body)
        if (!taskId.isNullOrBlank()) payload.put("task_id", taskId)
        call("POST", "/api/messages", payload)
    }

    suspend fun reportTask(taskId: String, report: String) {
        call("POST", "/api/tasks/$taskId/report", JSONObject().put("report", report))
    }

    suspend fun setStatus(status: String) {
        runCatching { call("POST", "/api/status", JSONObject().put("status", status)) }
    }

    private suspend fun call(
        method: String,
        path: String,
        payload: JSONObject?,
        auth: Boolean = true,
    ): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(base + path)
            .header("Accept", "application/json")
        if (auth && settings.officeToken.isNotBlank()) {
            builder.header("Authorization", "Bearer ${settings.officeToken}")
        }
        if (method == "POST") {
            builder.post((payload ?: JSONObject()).toString().toRequestBody(JSON_MEDIA))
        } else {
            builder.get()
        }
        http.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw RoomException(
                    when (response.code) {
                        401, 403 -> "Grup menolak token Jarvis (HTTP ${response.code}). Gabung ulang di tab Kantor."
                        else -> "Grup HTTP ${response.code}: ${body.take(200)}"
                    },
                )
            }
            if (body.isBlank()) JSONObject() else runCatching { JSONObject(body) }
                .getOrElse { throw RoomException("Jawaban grup bukan JSON: ${body.take(200)}") }
        }
    }

    private companion object {
        val JSON_MEDIA = "application/json".toMediaType()
    }
}
