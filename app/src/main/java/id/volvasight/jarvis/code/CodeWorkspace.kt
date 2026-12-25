package id.volvasight.jarvis.code

import java.io.File

/**
 * Workspace coding lokal Jarvis: proyek teks di filesDir/coding/<proyek>/.
 * Semua path divalidasi di dalam root proyek (anti path traversal);
 * file biner/gede ditolak agar konteks otak tidak meledak.
 */
class CodeWorkspace(private val root: File) {

    fun projects(): List<String> =
        root.listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted() ?: emptyList()

    fun createProject(name: String): String {
        val clean = sanitizeName(name)
        val dir = File(root, clean)
        if (!dir.exists()) dir.mkdirs()
        return clean
    }

    fun listFiles(project: String): List<String> {
        val dir = projectDir(project)
        if (!dir.exists()) return emptyList()
        return dir.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(dir).path.replace('\\', '/') }
            .sorted()
            .take(MAX_LIST)
            .toList()
    }

    fun readFile(project: String, path: String): String {
        val f = resolve(project, path)
        require(f.isFile) { "File $path tidak ada di proyek $project." }
        require(f.length() <= MAX_FILE_BYTES) { "File $path terlalu besar (${f.length()} byte)." }
        val text = f.readText(Charsets.UTF_8)
        require(!text.contains('\u0000')) { "File $path biner, tidak dibaca sebagai teks." }
        return text
    }

    fun exists(project: String, path: String): Boolean =
        runCatching { resolve(project, path).isFile }.getOrDefault(false)

    /** Tulis file; kembalikan diff ringkas vs isi lama (kosong bila file baru). */
    fun writeFile(project: String, path: String, content: String): String {
        require(content.toByteArray(Charsets.UTF_8).size <= MAX_FILE_BYTES) {
            "Isi terlalu besar, maks $MAX_FILE_BYTES byte per file."
        }
        val f = resolve(project, path)
        val old = if (f.isFile) runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("") else null
        f.parentFile?.mkdirs()
        f.writeText(content, Charsets.UTF_8)
        return if (old == null) "File baru $path (${content.lines().size} baris)."
        else diffSummary(old, content)
    }

    fun deleteFile(project: String, path: String): Boolean {
        val f = resolve(project, path)
        return f.isFile && f.delete()
    }

    fun search(project: String, query: String): String {
        require(query.isNotBlank()) { "Kata pencarian kosong." }
        val dir = projectDir(project)
        if (!dir.exists()) return "Proyek $project tidak ada."
        val hits = mutableListOf<String>()
        dir.walkTopDown().filter { it.isFile && it.length() <= MAX_FILE_BYTES }.forEach { f ->
            val rel = f.relativeTo(dir).path.replace('\\', '/')
            runCatching { f.readLines(Charsets.UTF_8) }.getOrDefault(emptyList())
                .forEachIndexed { i, line ->
                    if (line.contains(query, ignoreCase = true) && hits.size < MAX_HITS) {
                        hits += "$rel:${i + 1}: ${line.trim().take(160)}"
                    }
                }
        }
        return if (hits.isEmpty()) "Tidak ketemu '$query' di proyek $project."
        else hits.joinToString("\n")
    }

    private fun projectDir(project: String): File = File(root, sanitizeName(project))

    private fun resolve(project: String, path: String): File {
        val dir = projectDir(project).canonicalFile
        val f = File(dir, path.trim().trimStart('/')).canonicalFile
        require(f.path == dir.path || f.path.startsWith(dir.path + File.separator)) {
            "Path $path keluar dari proyek, ditolak."
        }
        return f
    }

    companion object {
        const val MAX_FILE_BYTES = 256 * 1024
        const val MAX_LIST = 500
        const val MAX_HITS = 60

        fun sanitizeName(name: String): String {
            val clean = name.trim().lowercase()
                .replace(Regex("[^a-z0-9._-]+"), "-")
                .trim('-', '.')
            require(clean.isNotBlank() && clean != "." && clean != "..") { "Nama proyek tidak valid." }
            return clean.take(64)
        }

        /** Diff ringkas berbasis baris: +tambah -hapus dan contoh baris berubah. */
        fun diffSummary(old: String, new: String): String {
            if (old == new) return "Tidak ada perubahan."
            val oldLines = old.lines()
            val newLines = new.lines()
            val oldSet = oldLines.groupingBy { it }.eachCount().toMutableMap()
            var added = 0
            val addedSample = mutableListOf<String>()
            for (line in newLines) {
                val c = oldSet[line] ?: 0
                if (c > 0) oldSet[line] = c - 1 else {
                    added++
                    if (addedSample.size < 8 && line.isNotBlank()) addedSample += "+ ${line.trim().take(120)}"
                }
            }
            val removed = oldSet.values.sum()
            return buildString {
                append("Diff: +$added baris, -$removed baris (${oldLines.size} -> ${newLines.size} baris).")
                if (addedSample.isNotEmpty()) append("\n").append(addedSample.joinToString("\n"))
            }
        }
    }
}
