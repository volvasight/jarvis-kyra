package id.volvasight.jarvis.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Update dari dalam aplikasi langsung dari GitHub Releases repo
 * volvasight/jarvis-kyra (keputusan Kyra, tanpa Cloudflare):
 * GET /repos/volvasight/jarvis-kyra/releases/latest, bandingkan versi tag
 * dengan versi terpasang, unduh asset APK terbaru lewat API URL asset
 * (Accept: application/octet-stream). Repo private: token GitHub opsional
 * (fine-grained read-only, terenkripsi Keystore) dipakai sebagai
 * Authorization bila diisi; bila repo publik, jalan tanpa token.
 * Changelog dari body release. TIDAK PERNAH memasang otomatis: Kyra yang
 * mengetuk "Unduh & pasang" dan mengonfirmasi di installer sistem.
 */
data class PatchInfo(
    val fromCode: Int,
    val name: String,
    val assetApiUrl: String,
    val size: Long,
    val sha256: String = "",
    val targetSha256: String = "",
)

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    /** API URL asset (api.github.com/…/releases/assets/<id>) untuk unduh bertoken. */
    val assetApiUrl: String,
    val apkName: String,
    val changelog: String,
    val sha256: String = "",
    val apkSize: Long = 0,
    /** Patch delta JVP1 untuk versionCode tertentu, bila release menyediakannya. */
    val patches: List<PatchInfo> = emptyList(),
) {
    fun patchFor(currentCode: Int): PatchInfo? = patches.firstOrNull { it.fromCode == currentCode }

    /** Lebih baru dari versi terpasang? versionCode body menang, selain itu semver tag. */
    fun isNewerThan(currentName: String, currentCode: Int): Boolean =
        if (versionCode > 0 && currentCode > 0) versionCode > currentCode
        else compareSemver(versionName, currentName) > 0
}

/** Bandingkan "0.4.2" vs "0.4.10" numerik per bagian; awalan v dibuang. */
fun compareSemver(a: String, b: String): Int {
    fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
        .substringBefore('-').split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    val pa = parts(a); val pb = parts(b)
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val d = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
        if (d != 0) return d
    }
    return 0
}

object UpdateManager {
    const val REPO = "volvasight/jarvis-kyra"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"

    /**
     * Parse respons GitHub Releases /latest. Asset APK dipilih yang namanya
     * Jarvis-*.apk (atau .apk pertama). sha256 dari field digest asset
     * ("sha256:<hex>") bila GitHub menyediakannya. versionCode dibaca dari
     * body release bila Paijo menulis "versionCode: N" di sana.
     */
    fun parseReleaseJson(json: String): UpdateInfo? = runCatching {
        val o = JSONObject(json)
        val tag = o.optString("tag_name").trim()
        if (tag.isBlank()) return null
        val body = o.optString("body")
        val assets = o.optJSONArray("assets") ?: return null
        var chosen: JSONObject? = null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            if (chosen == null || name.startsWith("Jarvis", ignoreCase = true)) chosen = a
            if (name.startsWith("Jarvis", ignoreCase = true)) break
        }
        val asset = chosen ?: return null
        val apiUrl = asset.optString("url").trim()
        if (!apiUrl.startsWith("https://")) return null
        val digest = asset.optString("digest").trim()
        // Metadata patch di body, satu baris per patch (tools/make_patch.py):
        // patch: from=18 file=Jarvis-v0.4.5-from18.jvpatch size=N sha256=<hex> targetSha256=<hex>
        val assetByName = mutableMapOf<String, JSONObject>()
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            assetByName[a.optString("name")] = a
        }
        val patches = Regex(
            """patch:\s*from=(\d+)\s+file=(\S+)\s+size=(\d+)(?:\s+sha256=([0-9a-fA-F]{64}))?(?:\s+targetSha256=([0-9a-fA-F]{64}))?""",
        ).findAll(body).mapNotNull { m ->
            val a = assetByName[m.groupValues[2]] ?: return@mapNotNull null
            val url = a.optString("url").trim()
            if (!url.startsWith("https://")) return@mapNotNull null
            PatchInfo(
                fromCode = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null,
                name = m.groupValues[2],
                assetApiUrl = url,
                size = m.groupValues[3].toLongOrNull() ?: a.optLong("size"),
                sha256 = m.groupValues[4].lowercase(),
                targetSha256 = m.groupValues[5].lowercase(),
            )
        }.toList()
        UpdateInfo(
            versionName = tag.removePrefix("v").removePrefix("V"),
            versionCode = Regex("""versionCode\s*[:=]\s*(\d+)""")
                .find(body)?.groupValues?.get(1)?.toIntOrNull() ?: 0,
            assetApiUrl = apiUrl,
            apkName = asset.optString("name").ifBlank { "Jarvis.apk" },
            changelog = body.trim(),
            sha256 = digest.removePrefix("sha256:").takeIf { digest.startsWith("sha256:") }
                ?.lowercase() ?: "",
            apkSize = asset.optLong("size"),
            patches = patches,
        )
    }.getOrNull()

    fun currentVersion(context: Context): Pair<String, Int> {
        val info = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull() ?: return "?" to 0
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt()
        else @Suppress("DEPRECATION") info.versionCode
        return (info.versionName ?: "?") to code
    }

    private fun open(url: String, token: String, accept: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", accept)
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer ${token.trim()}")
        }

    suspend fun check(githubToken: String): UpdateInfo = withContext(Dispatchers.IO) {
        val conn = open(LATEST_URL, githubToken, "application/vnd.github+json")
        try {
            when (val code = conn.responseCode) {
                in 200..299 -> Unit
                401, 403, 404 -> error(
                    "GitHub menolak cek update (HTTP $code) Kyra. Repo masih private: " +
                        "isi token GitHub read-only di Pengaturan → Update.",
                )
                else -> error("GitHub menjawab HTTP $code saat cek update Kyra.")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parseReleaseJson(body)
                ?: error("Release terbaru tidak punya asset APK Jarvis Kyra.")
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadAsset(
        apiUrl: String, githubToken: String, target: File,
        onProgress: (Float) -> Unit,
    ) {
        val conn = open(apiUrl, githubToken, "application/octet-stream")
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("Unduh patch gagal: HTTP $code Kyra.")
            val total = conn.contentLengthLong
            var done = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onProgress(if (total > 0) done.toFloat() / total else -1f)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (target.length() <= 0L) error("File patch kosong Kyra.")
    }

    /**
     * Unduh update ke cache/updates dengan progress 0f..1f (-1 tak diketahui).
     * Bila release punya patch JVP1 untuk versionCode terpasang, unduh patch
     * saja, terapkan ke APK terpasang (sourceDir), verifikasi sha256 target
     * byte-identik sebelum installer. Gagal apa pun di jalur patch ->
     * fallback otomatis unduh full (dilaporkan lewat onStatus, jujur).
     * Catatan: v0.4.2 belum kenal patch, jadi naik ke v0.4.4 sekali ini
     * tetap full; patch berlaku mulai update sesudahnya.
     */
    suspend fun download(
        context: Context,
        info: UpdateInfo,
        githubToken: String,
        onProgress: (Float) -> Unit,
        onStatus: (String) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val (_, currentCode) = currentVersion(context)
        val patch = info.patchFor(currentCode)
        if (patch != null) {
            runCatching {
                onStatus(
                    "Mengunduh patch saja Kyra (${patch.size / 1_000_000} MB, " +
                        "bukan full ${info.apkSize / 1_000_000} MB)…",
                )
                val patchFile = File(dir, patch.name)
                downloadAsset(patch.assetApiUrl, githubToken, patchFile, onProgress)
                if (patch.sha256.isNotBlank() &&
                    !sha256Hex(patchFile).equals(patch.sha256, true)
                ) error("sha256 patch tidak cocok Kyra.")
                val base = File(context.applicationInfo.sourceDir)
                val target = File(dir, info.apkName)
                JarvisPatch.apply(base, patchFile, target)
                val expect = patch.targetSha256.ifBlank { info.sha256 }
                if (expect.isNotBlank() && !sha256Hex(target).equals(expect, true)) {
                    target.delete()
                    error("sha256 hasil patch tidak cocok Kyra.")
                }
                onStatus("Patch terpasang + terverifikasi byte-identik Kyra. Membuka installer…")
                return@withContext target
            }.onFailure {
                onStatus("Patch gagal (${it.message}) Kyra, lanjut unduh full…")
            }
        }
        val target = File(dir, info.apkName)
        val conn = open(info.assetApiUrl, githubToken, "application/octet-stream")
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error(
                    if (code == 401 || code == 403 || code == 404) {
                        "Unduh APK ditolak GitHub (HTTP $code) Kyra. Cek token GitHub-mu."
                    } else "Unduh APK gagal: HTTP $code Kyra."
                )
            }
            val total = conn.contentLengthLong
            var done = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onProgress(if (total > 0) done.toFloat() / total else -1f)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (target.length() <= 0L) error("File APK kosong Kyra, unduhan gagal.")
        if (info.sha256.isNotBlank()) {
            val actual = sha256Hex(target)
            if (!actual.equals(info.sha256, ignoreCase = true)) {
                target.delete()
                error("sha256 APK tidak cocok Kyra, file dibuang demi keamanan.")
            }
        }
        target
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Arahkan Kyra memberi izin "install aplikasi tidak dikenal" untuk Jarvis. */
    fun installPermissionIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Buka installer Android; Kyra tetap mengonfirmasi pemasangan di sana. */
    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", apk,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
