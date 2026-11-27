package com.costcogoldalerts.app

import com.costcogoldalerts.app.update.GitHubAppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubAppUpdaterTest {

    @Test
    fun isNewerVersion_comparesSemverProperly() {
        assertTrue(GitHubAppUpdater.isNewerVersion("1.1.0", "1.0.0"))
        assertTrue(GitHubAppUpdater.isNewerVersion("v2.0.0", "1.9.9"))
        assertTrue(GitHubAppUpdater.isNewerVersion("1.0.2", "1.0.1"))
        assertFalse(GitHubAppUpdater.isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(GitHubAppUpdater.isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun parseLatestReleaseJson_extractsApkAssetWhenNewer() {
        val updater = GitHubAppUpdater()
        val payload = """
            {
              "tag_name": "v1.2.0",
              "draft": false,
              "body": "Added silver alerts and faster refresh",
              "assets": [
                {
                  "name": "CostcoGoldAlerts.apk",
                  "browser_download_url": "https://github.com/prasanthgajula08/costco-gold-alerts/releases/download/v1.2.0/CostcoGoldAlerts.apk",
                  "size": 4521000
                }
              ]
            }
        """.trimIndent()

        val update = updater.parseLatestReleaseJson(payload, "1.0.0")
        assertNotNull(update)
        assertEquals("v1.2.0", update?.tagName)
        assertEquals("1.2.0", update?.versionName)
        assertEquals(4521000L, update?.assetSizeBytes)

        assertNull(updater.parseLatestReleaseJson(payload, "1.2.0"))
    }
}
