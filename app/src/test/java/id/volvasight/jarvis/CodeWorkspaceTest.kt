package id.volvasight.jarvis

import id.volvasight.jarvis.code.CodeWorkspace
import id.volvasight.jarvis.code.GitHubCoding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CodeWorkspaceTest {
    private fun ws(): CodeWorkspace =
        CodeWorkspace(Files.createTempDirectory("jarvis-coding").toFile())

    @Test fun writeReadListSearch() {
        val w = ws()
        w.createProject("Proyek Ku")
        w.writeFile("proyek-ku", "src/Main.kt", "fun main() { println(\"halo\") }")
        assertEquals(listOf("proyek-ku"), w.projects())
        assertEquals(listOf("src/Main.kt"), w.listFiles("proyek-ku"))
        assertTrue(w.readFile("proyek-ku", "src/Main.kt").contains("halo"))
        assertTrue(w.search("proyek-ku", "println").contains("src/Main.kt:1"))
        assertTrue(w.deleteFile("proyek-ku", "src/Main.kt"))
    }

    @Test fun pathTraversalDitolak() {
        val w = ws()
        w.createProject("a")
        try {
            w.writeFile("a", "../kabur.txt", "x")
            fail("path traversal harus ditolak")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("keluar"))
        }
    }

    @Test fun diffSummary() {
        val d = CodeWorkspace.diffSummary("satu\ndua\n", "satu\ntiga\nempat\n")
        assertTrue(d.contains("+2"))
        assertTrue(d.contains("-1"))
        assertEquals("Tidak ada perubahan.", CodeWorkspace.diffSummary("x", "x"))
    }

    @Test fun splitRepo() {
        assertEquals("volvasight" to "jarvis-kyra", GitHubCoding.splitRepo("volvasight/jarvis-kyra"))
        try {
            GitHubCoding.splitRepo("tanpa-owner")
            fail("format repo salah harus ditolak")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("owner/nama"))
        }
    }
}
