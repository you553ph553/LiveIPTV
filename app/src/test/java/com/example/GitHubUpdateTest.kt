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
        assertEquals("you553ph553/LiveIPTV", GitHubUpdateManager.normalizeRepoSlug("you553ph553/liveIPTV"))
        assertEquals("you553ph553/LiveIPTV", GitHubUpdateManager.normalizeRepoSlug("you553ph553/LiveIPTV"))
        assertEquals(
            "you553ph553/LiveIPTV",
            GitHubUpdateManager.normalizeRepoSlug("https://github.com/you553ph553/LiveIPTV/releases/tag/v3.3")
        )
        assertEquals(
            "you553ph553/LiveIPTV",
            GitHubUpdateManager.normalizeRepoSlug("https://github.com/you553ph553/LiveIPTV/releases/download/v3.3/LiveIPTV-v3.3.apk")
        )
        assertEquals(
            "you553ph553/LiveIPTV",
            GitHubUpdateManager.normalizeRepoSlug("https://github.com/you553ph553/LiveIPTV.git/")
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
                "assets": [{"name": "LiveIPTV-v3.5.apk", "browser_download_url": "https://github.com/you553ph553/LiveIPTV/releases/download/v3.5/LiveIPTV-v3.5.apk", "size": 123456}]
              },
              {
                "tag_name": "v3.4",
                "name": "Live IPTV v3.4",
                "draft": false,
                "body": "Notes",
                "assets": [{"name": "LiveIPTV-v3.4.apk", "browser_download_url": "http://github.com/you553ph553/LiveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk", "size": 999999}]
              }
            ]
        """.trimIndent()

        val list = GitHubUpdateManager.parseReleasesApiJson(sampleJson)
        assertEquals(1, list.size)
        assertEquals("v3.4", list[0].tagName)
        assertEquals("https://github.com/you553ph553/LiveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk", list[0].apkUrl)
    }

    @Test
    fun parseExpandedAssetsHtml_andReleasesPageHtml_extractApkDownloadUrl() {
        val expandedHtml = """
            <ul>
              <li><a href="/you553ph553/LiveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk">LiveIPTV-v3.4.apk</a></li>
            </ul>
        """.trimIndent()
        val info = GitHubUpdateManager.parseExpandedAssetsHtml(expandedHtml, "you553ph553/LiveIPTV", "v3.4")
        assertNotNull(info)
        assertEquals("v3.4", info!!.tagName)
        assertEquals("https://github.com/you553ph553/LiveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk", info.apkUrl)

        val releasesHtml = """
            <a href="/you553ph553/LiveIPTV/releases/download/v3.2/LiveIPTV-v3.2.apk">v3.2</a>
            <a href="/you553ph553/LiveIPTV/releases/download/v3.5/LiveIPTV-v3.5.apk">v3.5</a>
        """.trimIndent()
        val newest = GitHubUpdateManager.parseReleasesPageHtml(releasesHtml, "you553ph553/LiveIPTV")
        assertNotNull(newest)
        assertEquals("v3.5", newest!!.tagName)
        assertEquals("https://github.com/you553ph553/LiveIPTV/releases/download/v3.5/LiveIPTV-v3.5.apk", newest.apkUrl)
    }

    @Test
    fun extractTagsFromReleasesHtml_findsLazyLoadedFragmentsAndTagLinks() {
        val html = """
            <a href="/you553ph553/LiveIPTV/releases/latest">Latest</a>
            <include-fragment src="/you553ph553/LiveIPTV/releases/expanded_assets/v3.6"></include-fragment>
            <a href="https://github.com/you553ph553/LiveIPTV/releases/tag/v3.5">v3.5</a>
        """.trimIndent()
        val tags = GitHubUpdateManager.extractTagsFromReleasesHtml(html, "you553ph553/LiveIPTV")
        assertEquals(listOf("v3.6", "v3.5"), tags)
    }

    @Test
    fun isValidApkZipFile_verifiesMagicBytesAndSize() {
        val tempDir = java.nio.file.Files.createTempDirectory("apktest").toFile()
        try {
            val validApk = java.io.File(tempDir, "valid.apk")
            java.io.FileOutputStream(validApk).use { out ->
                out.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
                out.write(ByteArray(120_000))
            }
            assertTrue(GitHubUpdateManager.isValidApkZipFile(validApk))

            val htmlFile = java.io.File(tempDir, "error.apk")
            java.io.FileOutputStream(htmlFile).use { out ->
                out.write("<html><body>404</body></html>".toByteArray())
                out.write(ByteArray(120_000))
            }
            assertFalse(GitHubUpdateManager.isValidApkZipFile(htmlFile))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun extractTagsFromAtomXml_andParseContentRangeTotalSize_workCorrectly() {
        val atomXml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <link rel="alternate" href="https://github.com/you553ph553/LiveIPTV/releases/tag/v3.7"/>
              </entry>
              <entry>
                <link rel="alternate" href="https://github.com/you553ph553/LiveIPTV/releases/tag/v3.6"/>
              </entry>
            </feed>
        """.trimIndent()
        assertEquals(
            listOf("v3.7", "v3.6"),
            GitHubUpdateManager.extractTagsFromAtomXml(atomXml, "you553ph553/LiveIPTV")
        )
        assertEquals(18452310L, GitHubUpdateManager.parseContentRangeTotalSize("bytes 0-0/18452310"))
        assertEquals(0L, GitHubUpdateManager.parseContentRangeTotalSize("bytes 0-0/*"))
        assertEquals(0L, GitHubUpdateManager.parseContentRangeTotalSize(null))
    }

    @Test
    fun extractVersionCode_andSha256_parseReleaseMetadataAndDigest() {
        val sampleHash = "a".repeat(64)
        val notes = """
            Correctifs Android TV
            versionCode: 3405
            SHA-256: $sampleHash
        """.trimIndent()
        assertEquals(3405, GitHubUpdateManager.extractVersionCode(notes))
        assertEquals(sampleHash, GitHubUpdateManager.extractSha256(null, notes))
        assertEquals(
            "b".repeat(64),
            GitHubUpdateManager.extractSha256("sha256:${"B".repeat(64)}", notes)
        )
    }

    @Test
    fun isRemoteUpdateAvailable_prefersVersionCodeAndFallsBackToSemanticVersion() {
        val base = com.example.data.GitHubReleaseInfo(
            tagName = "v3.3",
            versionName = "3.3",
            releaseName = "Live IPTV v3.3",
            notes = "",
            apkUrl = "https://github.com/you553ph553/LiveIPTV/releases/download/v3.3/LiveIPTV-v3.3.apk",
            apkName = "LiveIPTV-v3.3.apk",
            apkSizeBytes = 3_500_000L
        )
        assertTrue(GitHubUpdateManager.isRemoteUpdateAvailable(base.copy(versionCode = 3400), "3.3", 3300))
        assertFalse(GitHubUpdateManager.isRemoteUpdateAvailable(base.copy(versionCode = 3200), "3.3", 3300))
        assertTrue(GitHubUpdateManager.isRemoteUpdateAvailable(base.copy(versionName = "3.4", versionCode = null), "3.3", 3300))
        assertFalse(GitHubUpdateManager.isRemoteUpdateAvailable(base.copy(versionName = "3.3", versionCode = null), "3.3", 3300))
    }

    @Test
    fun isAllowedGithubDownloadUrl_acceptsOnlyHttpsGithubHosts() {
        assertTrue(
            GitHubUpdateManager.isAllowedGithubDownloadUrl(
                "https://github.com/you553ph553/LiveIPTV/releases/download/v3.4/LiveIPTV-v3.4.apk"
            )
        )
        assertTrue(
            GitHubUpdateManager.isAllowedGithubDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/foo"
            )
        )
        assertFalse(GitHubUpdateManager.isAllowedGithubDownloadUrl("http://github.com/a/b.apk"))
        assertFalse(GitHubUpdateManager.isAllowedGithubDownloadUrl("https://evil.example.com/a.apk"))
    }

    @Test
    fun toFriendlyError_mapsNetworkTimeoutStorageAndPreservesUpdateException() {
        val networkErr = GitHubUpdateManager.toFriendlyError(java.net.UnknownHostException("github.com"))
        assertEquals("Connexion Internet requise", networkErr.title)
        assertTrue(networkErr.hint.contains("Wi-Fi"))

        val timeoutErr = GitHubUpdateManager.toFriendlyError(java.net.SocketTimeoutException("Read timed out"))
        assertEquals("Délai dépassé", timeoutErr.title)

        val storageErr = GitHubUpdateManager.toFriendlyError(java.io.IOException("write failed: ENOSPC (No space left on device)"))
        assertEquals("Stockage insuffisant", storageErr.title)

        val custom = com.example.data.UpdateErrorInfo(
            title = "Titre personnalisé",
            message = "Explication claire",
            hint = "Action conseillée",
            technicalDetail = "HTTP 404"
        )
        val preserved = GitHubUpdateManager.toFriendlyError(com.example.data.UpdateException(custom))
        assertEquals(custom, preserved)
    }
}
