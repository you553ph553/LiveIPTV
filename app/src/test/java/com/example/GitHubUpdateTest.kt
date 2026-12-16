package com.example

import com.example.data.GitHubUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateTest {

    @Test
    fun normalizeRepoSlug_extractsOwnerAndRepo() {
        assertEquals("you553ph553/liveIPTV", GitHubUpdateManager.normalizeRepoSlug("you553ph553/liveIPTV"))
        assertEquals(
            "you553ph553/liveIPTV",
            GitHubUpdateManager.normalizeRepoSlug("https://github.com/you553ph553/liveIPTV")
        )
        assertEquals(
            "you553ph553/liveIPTV",
            GitHubUpdateManager.normalizeRepoSlug("http://github.com/you553ph553/liveIPTV/releases/download/v3.3/LiveIPTV-v3.3.apk")
        )
        assertEquals(
            "you553ph553/liveIPTV",
            GitHubUpdateManager.normalizeRepoSlug("https://github.com/you553ph553/liveIPTV.git/")
        )
        assertEquals("", GitHubUpdateManager.normalizeRepoSlug("invalid"))
    }

    @Test
    fun isRemoteVersionNewer_comparesSemanticTagsProperly() {
        assertTrue(GitHubUpdateManager.isRemoteVersionNewer("v3.3", "3.2"))
        assertTrue(GitHubUpdateManager.isRemoteVersionNewer("v3.10", "3.2"))
        assertTrue(GitHubUpdateManager.isRemoteVersionNewer("v4.0", "3.9"))
        assertFalse(GitHubUpdateManager.isRemoteVersionNewer("v3.2", "3.2"))
        assertFalse(GitHubUpdateManager.isRemoteVersionNewer("v3.0", "3.2"))
        assertFalse(GitHubUpdateManager.isRemoteVersionNewer("v1.9", "2.0"))
    }

    @Test
    fun parseReleasesApiJson_selectsReleaseWithApkAndSkipsDrafts() {
        val sampleJson = """
            [
              {
                "tag_name": "v3.5",
                "name": "Draft",
                "draft": true,
                "assets": [{"name": "LiveIPTV-v3.5.apk", "browser_download_url": "https://github.com/you553ph553/liveIPTV/releases/download/v3.5/LiveIPTV-v3.5.apk", "size": 123456}]
              },
              {
                "tag_name": "v3.4",
                "name": "Live IPTV v3.4",
                "draft": false,
                "body": "Notes",
                "assets": [{"name": "LiveIPTV-v3.4.apk", "browser_download_url": "http://github.com/you553ph553/liveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk", "size": 999999}]
              }
            ]
        """.trimIndent()

        val list = GitHubUpdateManager.parseReleasesApiJson(sampleJson)
        assertEquals(1, list.size)
        assertEquals("v3.4", list[0].tagName)
        assertEquals("https://github.com/you553ph553/liveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk", list[0].apkUrl)
    }

    @Test
    fun parseExpandedAssetsHtml_andReleasesPageHtml_extractApkDownloadUrl() {
        val expandedHtml = """
            <ul>
              <li><a href="/you553ph553/liveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk">LiveIPTV-v3.4.apk</a></li>
            </ul>
        """.trimIndent()
        val info = GitHubUpdateManager.parseExpandedAssetsHtml(expandedHtml, "you553ph553/liveIPTV", "v3.4")
        assertNotNull(info)
        assertEquals("v3.4", info!!.tagName)
        assertEquals("https://github.com/you553ph553/liveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk", info.apkUrl)

        val releasesHtml = """
            <a href="/you553ph553/liveIPTV/releases/download/v3.2/LiveIPTV-v3.2.apk">v3.2</a>
            <a href="/you553ph553/liveIPTV/releases/download/v3.5/LiveIPTV-v3.5.apk">v3.5</a>
        """.trimIndent()
        val newest = GitHubUpdateManager.parseReleasesPageHtml(releasesHtml, "you553ph553/liveIPTV")
        assertNotNull(newest)
        assertEquals("v3.5", newest!!.tagName)
        assertEquals("https://github.com/you553ph553/liveIPTV/releases/download/v3.5/LiveIPTV-v3.5.apk", newest.apkUrl)
    }
}
