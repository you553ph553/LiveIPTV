package com.example

import com.example.data.GitHubUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateTest {

    @Test
    fun normalizeRepoSlug_extractsOwnerAndRepo() {
        assertEquals("youssef/LiveIPTV", GitHubUpdateManager.normalizeRepoSlug("youssef/LiveIPTV"))
        assertEquals("youssef/LiveIPTV", GitHubUpdateManager.normalizeRepoSlug("https://github.com/youssef/LiveIPTV"))
        assertEquals("youssef/LiveIPTV", GitHubUpdateManager.normalizeRepoSlug("https://github.com/youssef/LiveIPTV.git/"))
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
}
