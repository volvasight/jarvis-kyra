package id.volvasight.jarvis.data

import android.content.Context
import id.volvasight.jarvis.net.ChatTurn
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Riwayat chat sederhana di filesDir (JSON). Trace ikut disimpan biar jejak Memora kelihatan. */
class HistoryStore(context: Context) {
    private val file = File(context.filesDir, "jarvis-history.json")

    fun load(): List<ChatTurn> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            ChatTurn(o.optString("role", "assistant"), o.optString("text"))
        }.filter { it.text.isNotBlank() }
    }.getOrDefault(emptyList())

    fun save(turns: List<ChatTurn>) {
        runCatching {
            val arr = JSONArray()
            turns.takeLast(200).forEach { turn ->
                arr.put(JSONObject().put("role", turn.role).put("text", turn.text))
            }
            file.writeText(arr.toString())
        }
    }

    fun clear() {
        runCatching { file.delete() }
    }
}
