package id.volvasight.jarvis

import id.volvasight.jarvis.update.UpdateManager
import id.volvasight.jarvis.update.compareSemver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {
    private val releaseJson = """
        {
          "tag_name": "v0.4.2",
          "body": "versionCode: 14\n- Update dari aplikasi\n- UI Pengaturan baru",
          "assets": [
            {"name": "source.zip", "url": "https://api.github.com/x/1"},
            {"name": "Jarvis-v0.4.2.apk",
             "url": "https://api.github.com/repos/volvasight/jarvis-kyra/releases/assets/42",
             "digest": "sha256:ABCDEF0123"}
          ]
        }
    """.trimIndent()

    @Test fun parseRelease() {
        val info = UpdateManager.parseReleaseJson(releaseJson)
        assertNotNull(info)
        assertEquals("0.4.2", info!!.versionName)
        assertEquals(14, info.versionCode)
        assertEquals("Jarvis-v0.4.2.apk", info.apkName)
        assertEquals("abcdef0123", info.sha256)
        assertTrue(info.changelog.contains("Update dari aplikasi"))
    }

    @Test fun parseRejectsNoApk() {
        assertNull(UpdateManager.parseReleaseJson("""{"tag_name":"v1","assets":[]}"""))
        assertNull(UpdateManager.parseReleaseJson("bukan json"))
    }

    @Test fun newerByCodeThenSemver() {
        val info = UpdateManager.parseReleaseJson(releaseJson)!!
        assertTrue(info.isNewerThan("0.4.1", 13))
        assertFalse(info.isNewerThan("0.4.2", 14))
        // Tanpa versionCode di body: banding semver tag.
        val noCode = info.copy(versionCode = 0)
        assertTrue(noCode.isNewerThan("0.4.1", 99))
        assertFalse(noCode.isNewerThan("0.4.2", 1))
    }

    @Test fun semverNumeric() {
        assertTrue(compareSemver("0.4.10", "0.4.2") > 0)
        assertTrue(compareSemver("v1.0.0", "0.9.9") > 0)
        assertEquals(0, compareSemver("0.4.2", "v0.4.2"))
    }
}
