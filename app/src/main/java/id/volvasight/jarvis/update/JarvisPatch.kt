package id.volvasight.jarvis.update

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * Format patch delta Jarvis "JVP1" (dibuat tools/make_patch.py):
 *   magic "JVP1" | varint baseSize | varint targetSize |
 *   baseSha256[32] | targetSha256[32] | gzip(ops)
 * ops: 'C' varint offset varint len   -> salin dari APK basis (terpasang)
 *      'I' varint len bytes[len]      -> literal baru
 * varint = unsigned LEB128.
 *
 * Rekonstruksi harus byte-identik dengan APK target supaya tanda tangan
 * APK v2 tetap sah: sha256 basis dicek sebelum mulai, sha256 hasil dicek
 * sesudah selesai; tidak cocok = file hasil dibuang, pemanggil fallback
 * ke unduh full. Applier Kotlin murni, tanpa library native.
 */
object JarvisPatch {
    private val MAGIC = byteArrayOf('J'.code.toByte(), 'V'.code.toByte(), 'P'.code.toByte(), '1'.code.toByte())

    data class Header(
        val baseSize: Long,
        val targetSize: Long,
        val baseSha256: String,
        val targetSha256: String,
    )

    private fun InputStream.readFullyExact(n: Int): ByteArray {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = read(buf, off, n - off)
            if (r < 0) error("Patch terpotong Kyra.")
            off += r
        }
        return buf
    }

    private fun InputStream.readVarint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            val b = read()
            if (b < 0) error("Patch terpotong Kyra.")
            result = result or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 63) error("Patch rusak Kyra (varint).")
        }
    }

    private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }

    fun readHeader(patch: File): Header =
        BufferedInputStream(FileInputStream(patch)).use { input ->
            val magic = input.readFullyExact(4)
            if (!magic.contentEquals(MAGIC)) error("Bukan patch Jarvis Kyra (magic).")
            val baseSize = input.readVarint()
            val targetSize = input.readVarint()
            val baseSha = input.readFullyExact(32).hex()
            val targetSha = input.readFullyExact(32).hex()
            Header(baseSize, targetSize, baseSha, targetSha)
        }

    /**
     * Terapkan [patch] ke [base] (APK terpasang), tulis hasil ke [out].
     * Melempar exception bila basis/hash/ukuran tidak cocok; [out] parsial
     * dihapus supaya tidak pernah sampai ke installer.
     */
    fun apply(base: File, patch: File, out: File): File {
        try {
            val header = readHeader(patch)
            if (base.length() != header.baseSize) {
                error("Ukuran APK terpasang tidak cocok untuk patch Kyra.")
            }
            if (!UpdateManager.sha256Hex(base).equals(header.baseSha256, true)) {
                error("APK terpasang beda dari basis patch Kyra.")
            }
            out.parentFile?.mkdirs()
            // Lewati header untuk membuka stream gzip ops.
            val raw = BufferedInputStream(FileInputStream(patch))
            raw.readFullyExact(4)
            raw.readVarint(); raw.readVarint()
            raw.readFullyExact(64)
            val digest = MessageDigest.getInstance("SHA-256")
            var written = 0L
            RandomAccessFile(base, "r").use { raf ->
                BufferedOutputStream(FileOutputStream(out)).use { output ->
                    GZIPInputStream(raw).use { ops ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val tag = ops.read()
                            if (tag < 0) break
                            when (tag.toChar()) {
                                'C' -> {
                                    val offset = ops.readVarint()
                                    var len = ops.readVarint()
                                    if (offset < 0 || len < 0 || offset + len > header.baseSize) {
                                        error("Patch rusak Kyra (COPY di luar basis).")
                                    }
                                    raf.seek(offset)
                                    while (len > 0) {
                                        val r = raf.read(buffer, 0, minOf(buffer.size.toLong(), len).toInt())
                                        if (r < 0) error("Patch terpotong Kyra (COPY).")
                                        output.write(buffer, 0, r)
                                        digest.update(buffer, 0, r)
                                        written += r; len -= r
                                    }
                                }
                                'I' -> {
                                    var len = ops.readVarint()
                                    if (len < 0) error("Patch rusak Kyra (INSERT).")
                                    while (len > 0) {
                                        val r = ops.read(buffer, 0, minOf(buffer.size.toLong(), len).toInt())
                                        if (r < 0) error("Patch terpotong Kyra (INSERT).")
                                        output.write(buffer, 0, r)
                                        digest.update(buffer, 0, r)
                                        written += r; len -= r
                                    }
                                }
                                else -> error("Patch rusak Kyra (op tidak dikenal).")
                            }
                            if (written > header.targetSize) error("Patch rusak Kyra (hasil kebesaran).")
                        }
                    }
                }
            }
            if (written != header.targetSize) error("Hasil patch ukurannya tidak cocok Kyra.")
            val actual = digest.digest().hex()
            if (!actual.equals(header.targetSha256, true)) {
                error("sha256 hasil patch tidak cocok Kyra, dibuang demi keamanan.")
            }
            return out
        } catch (e: Exception) {
            runCatching { out.delete() }
            throw e
        }
    }
}
