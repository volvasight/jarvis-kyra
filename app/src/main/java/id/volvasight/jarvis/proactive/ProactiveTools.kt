package id.volvasight.jarvis.proactive

import org.json.JSONObject

/** Definisi tool proaktif untuk otak. */
object ProactiveTools {
    fun definitions(): List<JSONObject> = listOf(
        fn(
            "proactive_notifications",
            "Baca notifikasi tersimpan lokal (hanya aplikasi allowlist Kyra, tanpa OTP/banking). " +
                "HANYA panggil bila Kyra minta dirangkum/dibacakan notifikasinya.",
            props("limit" to num("jumlah maks, default 10")),
            emptyList(),
        ),
        fn(
            "proactive_add_reminder",
            "Buat pengingat lokal dengan alarm. Isi menitDariSekarang ATAU jam (HH:mm hari ini/besok).",
            props(
                "text" to str("isi pengingat"),
                "menitDariSekarang" to num("menit dari sekarang"),
                "jam" to str("jam HH:mm"),
            ),
            listOf("text"),
        ),
        fn(
            "proactive_list_reminders",
            "Daftar pengingat lokal Kyra yang belum selesai.",
            props(), emptyList(),
        ),
        fn(
            "proactive_delete_reminder",
            "Hapus pengingat lokal berdasarkan id dari proactive_list_reminders.",
            props("id" to str("id pengingat")),
            listOf("id"),
        ),
        fn(
            "proactive_briefing",
            "Briefing lokal sekarang: agenda kalender hari ini + pengingat + notifikasi semalam. " +
                "Tidak ada cuaca (jangan karang); cuaca hanya via tool MCP Kyra bila ada.",
            props(), emptyList(),
        ),
    )

    private fun str(desc: String) = JSONObject().put("type", "string").put("description", desc)
    private fun num(desc: String) = JSONObject().put("type", "number").put("description", desc)
    private fun props(vararg pairs: Pair<String, JSONObject>): JSONObject {
        val o = JSONObject()
        pairs.forEach { o.put(it.first, it.second) }
        return o
    }

    private fun fn(
        name: String, desc: String, properties: JSONObject, required: List<String>,
    ): JSONObject = JSONObject().put("type", "function").put(
        "function",
        JSONObject().put("name", name).put("description", desc).put(
            "parameters",
            JSONObject().put("type", "object").put("properties", properties)
                .put("required", org.json.JSONArray(required)),
        ),
    )
}
