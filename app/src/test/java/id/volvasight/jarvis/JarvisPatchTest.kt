package id.volvasight.jarvis

import id.volvasight.jarvis.update.JarvisPatch
import id.volvasight.jarvis.update.UpdateManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JarvisPatchTest {
    private fun varint(n: Long): ByteArray {
        val out = ByteArrayOutputStream()
        var v = n
        while (true) {
            val b = (v and 0x7f).toInt(); v = v ushr 7
            if (v != 0L) out.write(b or 0x80) else { out.write(b); break }
        }
        return out.toByteArray()
    }

    /** Bangun patch JVP1 sama seperti tools/make_patch.py. */
    private fun buildPatch(base: ByteArray, target: ByteArray, ops: ByteArray): ByteArray {
        val gz = ByteArrayOutputStream()
        GZIPOutputStream(gz).use { it.write(ops) }
        val sha = { b: ByteArray -> MessageDigest.getInstance("SHA-256").digest(b) }
        return "JVP1".toByteArray() + varint(base.size.toLong()) +
            varint(target.size.toLong()) + sha(base) + sha(target) + gz.toByteArray()
    }

    @Test fun applyCopyInsertByteIdentical() {
        val base = ByteArray(100_000) { (it * 31 % 251).toByte() }
        val literal = "fitur-baru".toByteArray()
        val target = base.copyOfRange(0, 40_000) + literal + base.copyOfRange(60_000, 100_000)
        val ops = ByteArrayOutputStream().apply {
            write('C'.code); write(varint(0)); write(varint(40_000))
            write('I'.code); write(varint(literal.size.toLong())); write(literal)
            write('C'.code); write(varint(60_000)); write(varint(40_000))
        }.toByteArray()
        val dir = createTempDir()
        val baseF = File(dir, "base.apk").apply { writeBytes(base) }
        val patchF = File(dir, "p.jvpatch").apply { writeBytes(buildPatch(base, target, ops)) }
        val out = File(dir, "out.apk")
        JarvisPatch.apply(baseF, patchF, out)
        assertArrayEquals(target, out.readBytes())
        assertEquals(
            MessageDigest.getInstance("SHA-256").digest(target)
                .joinToString("") { "%02x".format(it) },
            UpdateManager.sha256Hex(out),
        )
    }

    @Test fun wrongBaseRejectedAndOutDeleted() {
        val base = ByteArray(1000) { 1 }
        val target = ByteArray(1000) { 2 }
        val ops = ByteArrayOutputStream().apply {
            write('I'.code); write(varint(1000)); write(target)
        }.toByteArray()
        val dir = createTempDir()
        val wrong = File(dir, "wrong.apk").apply { writeBytes(ByteArray(1000) { 9 }) }
        val patchF = File(dir, "p.jvpatch").apply { writeBytes(buildPatch(base, target, ops)) }
        val out = File(dir, "out.apk")
        assertThrows(Exception::class.java) { JarvisPatch.apply(wrong, patchF, out) }
        assertEquals(false, out.exists())
    }

    @Test fun parsePatchMetadata() {
        val json = """
        {"tag_name":"v0.4.5",
         "body":"versionCode: 19\npatch: from=18 file=Jarvis-v0.4.5-from18.jvpatch size=1234567 sha256=${"a".repeat(64)} targetSha256=${"b".repeat(64)}",
         "assets":[
           {"name":"Jarvis-v0.4.5.apk","url":"https://api.github.com/x/1","size":119000000,
            "digest":"sha256:${"b".repeat(64)}"},
           {"name":"Jarvis-v0.4.5-from18.jvpatch","url":"https://api.github.com/x/2","size":1234567}
         ]}
        """.trimIndent()
        val info = UpdateManager.parseReleaseJson(json)!!
        assertEquals(119000000L, info.apkSize)
        val patch = info.patchFor(18)!!
        assertEquals(1234567L, patch.size)
        assertEquals("a".repeat(64), patch.sha256)
        assertEquals("b".repeat(64), patch.targetSha256)
        assertEquals(null, info.patchFor(14))
    }
}
