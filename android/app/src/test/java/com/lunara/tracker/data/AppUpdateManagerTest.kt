package com.lunara.tracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {
    @Test
    fun `isNewerVersion compares semantic versions numerically`() {
        assertTrue(AppUpdateManager.isNewerVersion("v2.1.0", "2.0.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v2.10.0", "2.2.0"))
        assertTrue(AppUpdateManager.isNewerVersion("2.0.1", "2.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v2.0.0", "2.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.9.9", "2.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("invalid", "2.0.0"))
    }

    @Test
    fun `isAllowedDownloadUrl enforces https and trusted github hosts`() {
        assertTrue(
            AppUpdateManager.isAllowedDownloadUrl(
                "https://github.com/89Aman/Lunara/releases/download/v2.1.0/lunara-release.apk"
            )
        )
        assertTrue(
            AppUpdateManager.isAllowedDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/lunara.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedDownloadUrl(
                "http://github.com/89Aman/Lunara/releases/download/v2.1.0/lunara-release.apk"
            )
        )
        assertFalse(
            AppUpdateManager.isAllowedDownloadUrl(
                "https://evil.example.com/lunara-release.apk"
            )
        )
    }

    @Test
    fun `parseGitHubRelease selects release apk when remote version is newer`() {
        val payload = """
            {
              "tag_name": "v2.1.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/89Aman/Lunara/releases/tag/v2.1.0",
              "body": "OTA updates and onboarding improvements",
              "assets": [
                {
                  "name": "lunara-debug.apk",
                  "size": 26000000,
                  "browser_download_url": "https://github.com/89Aman/Lunara/releases/download/v2.1.0/lunara-debug.apk"
                },
                {
                  "name": "lunara-v2.1.0-release.apk",
                  "size": 7000000,
                  "browser_download_url": "https://github.com/89Aman/Lunara/releases/download/v2.1.0/lunara-v2.1.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateManager.parseGitHubRelease(payload, "2.0.0")
        assertNotNull(info)
        assertEquals("2.1.0", info?.versionName)
        assertEquals(7000000L, info?.apkSizeBytes)
        assertTrue(info?.apkDownloadUrl?.endsWith("lunara-v2.1.0-release.apk") == true)
    }

    @Test
    fun `parseGitHubRelease ignores prerelease and up-to-date tags`() {
        val prerelease = """
            {
              "tag_name": "v2.2.0-beta.1",
              "draft": false,
              "prerelease": true,
              "assets": [
                {
                  "name": "lunara-release.apk",
                  "size": 7000000,
                  "browser_download_url": "https://github.com/89Aman/Lunara/releases/download/v2.2.0-beta.1/lunara-release.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateManager.parseGitHubRelease(prerelease, "2.0.0"))
    }
}
