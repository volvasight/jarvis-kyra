package id.volvasight.jarvis

import id.volvasight.jarvis.data.JarvisSkill
import id.volvasight.jarvis.data.SkillException
import id.volvasight.jarvis.data.SkillParser
import id.volvasight.jarvis.data.SkillStatus
import id.volvasight.jarvis.data.SkillStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillStoreTest {
    private val sample = """
        ---
        name: ringkas-notifikasi
        description: Meringkas notifikasi dan pesan masuk
        version: 2
        ---
        Kelompokkan per pengirim, yang mendesak dulu.
    """.trimIndent()

    @Test fun parseFrontmatter() {
        val (name, description, version) = SkillParser.parse(sample)
        assertEquals("ringkas-notifikasi", name)
        assertEquals("Meringkas notifikasi dan pesan masuk", description)
        assertEquals("2", version)
        assertTrue(SkillParser.bodyOf(sample).startsWith("Kelompokkan"))
    }

    @Test fun parseRejectsMissingFields() {
        assertThrows(SkillException::class.java) {
            SkillParser.parse("---\ndescription: tanpa nama\n---\nisi")
        }
        assertThrows(SkillException::class.java) {
            SkillParser.parse("---\nname: tanpa-deskripsi\n---\nisi")
        }
        assertThrows(SkillException::class.java) { SkillParser.parse("bukan skill") }
    }

    @Test fun relevanceMatchesKeywords() {
        val skill = JarvisSkill(
            slug = "ringkas-notifikasi", name = "ringkas-notifikasi",
            description = "Meringkas notifikasi dan pesan masuk", version = "2",
            source = "file", status = SkillStatus.DISETUJUI, enabled = true,
            body = "", raw = sample, hash = "",
        )
        assertTrue(SkillParser.relevance(skill, "tolong ringkas notifikasi hari ini") > 0)
        assertEquals(0, SkillParser.relevance(skill, "putar lagu jazz"))
    }

    @Test fun extractInstallFromGroup() {
        val withCode = "@jarvis install-skill\n```markdown\n$sample\n```"
        val payload = SkillStore.extractInstall(withCode, "jarvis")
        assertTrue(payload is SkillStore.InstallPayload.Content)
        val withUrl = "@jarvis install-skill https://github.com/a/b/blob/main/SKILL.md"
        val urlPayload = SkillStore.extractInstall(withUrl, "jarvis")
        assertTrue(urlPayload is SkillStore.InstallPayload.Url)
        assertNull(SkillStore.extractInstall("@jarvis halo", "jarvis"))
        assertEquals(
            "https://raw.githubusercontent.com/a/b/main/SKILL.md",
            SkillStore.normalizeUrl("https://github.com/a/b/blob/main/SKILL.md"),
        )
    }
}
