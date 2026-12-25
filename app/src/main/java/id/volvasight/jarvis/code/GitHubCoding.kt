package id.volvasight.jarvis.code

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64

/**
 * Coding GitHub dari HP lewat REST API resmi (Contents/Git Data/Pulls/Actions).
 * Token dari Pengaturan (terenkripsi Keystore), tidak pernah di repo/chat.
 * Rem ditegakkan pemanggil (BrainClient): semua tulis wajib kartu izin,
 * push langsung ke branch utama ditolak di sini, tidak ada force.
 */
class GitHubCoding(
    private val token: String,
    private val http: OkHttpClient,
) {
    private fun requireToken() {
        if (token.isBlank()) throw IOException(
            "Token GitHub coding belum diisi Kyra. Isi di tab Coding (fine-grained: " +
                "Contents + Pull requests + Actions, read/write, repo yang dipilih).",
        )
    }

    suspend fun readRepo(repo: String, path: String, ref: String): String {
        requireToken()
        val (owner, name) = splitRepo(repo)
        val url = "$API/repos/$owner/$name/contents/${encodePath(path)}" +
            if (ref.isNotBlank()) "?ref=${enc(ref)}" else ""
        val body = request("GET", url)
        val trimmed = body.trimStart()
        return if (trimmed.startsWith("[")) {
            val arr = JSONArray(body)
            (0 until arr.length()).joinToString("\n") { i ->
                val o = arr.optJSONObject(i) ?: JSONObject()
                "${o.optString("type")} ${o.optString("path")}"
            }.ifBlank { "Folder kosong." }
        } else {
            val o = JSONObject(body)
            val content = o.optString("content").replace("\n", "")
            if (o.optString("encoding") == "base64" && content.isNotBlank()) {
                val text = String(Base64.getDecoder().decode(content), Charsets.UTF_8)
                if (text.contains('\u0000')) "File biner, tidak ditampilkan."
                else text.take(MAX_READ_CHARS)
            } else "File ${o.optString("path")} (${o.optLong("size")} byte) tidak bisa ditampilkan sebagai teks."
        }
    }

    /** Buat branch baru dari branch asal (default branch repo bila kosong). */
    suspend fun createBranch(repo: String, branch: String, from: String): String {
        requireToken()
        val (owner, name) = splitRepo(repo)
        val base = from.ifBlank {
            JSONObject(request("GET", "$API/repos/$owner/$name")).optString("default_branch", "main")
        }
        val refObj = JSONObject(request("GET", "$API/repos/$owner/$name/git/ref/heads/${enc(base)}"))
        val sha = refObj.optJSONObject("object")?.optString("sha").orEmpty()
        if (sha.isBlank()) throw IOException("Branch asal $base tidak ketemu di $repo.")
        request(
            "POST", "$API/repos/$owner/$name/git/refs",
            JSONObject().put("ref", "refs/heads/$branch").put("sha", sha),
        )
        return "Branch $branch dibuat dari $base di $repo."
    }

    /** Commit satu file ke branch (bukan branch utama). Buat/timpa via Contents API. */
    suspend fun commitFile(
        repo: String, branch: String, path: String, content: String, message: String,
    ): String {
        requireToken()
        val (owner, name) = splitRepo(repo)
        val defaultBranch = JSONObject(request("GET", "$API/repos/$owner/$name"))
            .optString("default_branch", "main")
        if (branch == defaultBranch) throw IOException(
            "Push langsung ke branch utama ($defaultBranch) ditolak. Buat branch dulu, lalu PR.",
        )
        // SHA file lama bila ada (wajib GitHub untuk update).
        val existingSha = runCatching {
            JSONObject(
                request(
                    "GET",
                    "$API/repos/$owner/$name/contents/${encodePath(path)}?ref=${enc(branch)}",
                ),
            ).optString("sha")
        }.getOrDefault("")
        val payload = JSONObject()
            .put("message", message.ifBlank { "Jarvis: ubah $path" })
            .put("content", Base64.getEncoder().encodeToString(content.toByteArray(Charsets.UTF_8)))
            .put("branch", branch)
        if (existingSha.isNotBlank()) payload.put("sha", existingSha)
        val out = JSONObject(
            request("PUT", "$API/repos/$owner/$name/contents/${encodePath(path)}", payload),
        )
        val commitSha = out.optJSONObject("commit")?.optString("sha").orEmpty().take(7)
        return "Commit $path ke $branch di $repo berhasil ($commitSha)."
    }

    suspend fun createPullRequest(
        repo: String, head: String, base: String, title: String, body: String,
    ): String {
        requireToken()
        val (owner, name) = splitRepo(repo)
        val baseBranch = base.ifBlank {
            JSONObject(request("GET", "$API/repos/$owner/$name")).optString("default_branch", "main")
        }
        val out = JSONObject(
            request(
                "POST", "$API/repos/$owner/$name/pulls",
                JSONObject().put("title", title).put("head", head)
                    .put("base", baseBranch).put("body", body),
            ),
        )
        return "PR dibuat: ${out.optString("html_url")}"
    }

    /** Picu workflow_dispatch (workflow harus punya trigger itu) lalu laporkan run terakhir. */
    suspend fun dispatchWorkflow(repo: String, workflow: String, ref: String): String {
        requireToken()
        val (owner, name) = splitRepo(repo)
        request(
            "POST",
            "$API/repos/$owner/$name/actions/workflows/${enc(workflow)}/dispatches",
            JSONObject().put("ref", ref.ifBlank { "main" }),
            expectNoContent = true,
        )
        return "Workflow $workflow dipicu di $repo (ref ${ref.ifBlank { "main" }}). " +
            "Pantau dengan github_ci_status."
    }

    suspend fun ciStatus(repo: String, branch: String): String {
        requireToken()
        val (owner, name) = splitRepo(repo)
        val url = "$API/repos/$owner/$name/actions/runs?per_page=5" +
            if (branch.isNotBlank()) "&branch=${enc(branch)}" else ""
        val runs = JSONObject(request("GET", url)).optJSONArray("workflow_runs") ?: JSONArray()
        if (runs.length() == 0) return "Belum ada run CI di $repo."
        return (0 until runs.length()).joinToString("\n") { i ->
            val r = runs.optJSONObject(i) ?: JSONObject()
            "#${r.optInt("run_number")} ${r.optString("name")} [${r.optString("head_branch")}] " +
                "${r.optString("status")}/${r.optString("conclusion", "-")} ${r.optString("html_url")}"
        }
    }

    private suspend fun request(
        method: String, url: String, payload: JSONObject? = null,
        expectNoContent: Boolean = false,
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post((payload ?: JSONObject()).toString().toRequestBody(JSON))
            "PUT" -> builder.put((payload ?: JSONObject()).toString().toRequestBody(JSON))
            else -> throw IOException("Method $method tidak didukung.")
        }
        http.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val msg = runCatching { JSONObject(body).optString("message") }.getOrDefault("")
                throw IOException(
                    "GitHub HTTP ${response.code}" + if (msg.isNotBlank()) ": $msg" else "",
                )
            }
            if (expectNoContent) "" else body
        }
    }

    companion object {
        private const val API = "https://api.github.com"
        private const val MAX_READ_CHARS = 24000
        private val JSON = "application/json".toMediaType()

        fun splitRepo(repo: String): Pair<String, String> {
            val parts = repo.trim().trim('/').split("/")
            require(parts.size == 2 && parts.all { it.isNotBlank() }) {
                "Format repo harus owner/nama, contoh volvasight/jarvis-kyra."
            }
            return parts[0] to parts[1]
        }

        private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
        private fun encodePath(path: String): String =
            path.trim().trim('/').split("/").joinToString("/") { enc(it) }
    }
}
