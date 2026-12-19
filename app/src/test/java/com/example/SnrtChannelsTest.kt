package com.example

import com.example.data.SnrtChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SnrtChannelsTest {

    private val alAoulaBase = "https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8"
    private val alAoulaLegacy = "https://cdn.live.easybroadcast.io/ts_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8"
    private val fixedNow = 1_700_000_000_000L

    @Test
    fun defaultChannels_containsFiveCoreAndTwoOptionalWithExpectedIds() {
        val primary = SnrtChannels.DEFAULT_CHANNELS.filter { !it.optional }
        val optional = SnrtChannels.DEFAULT_CHANNELS.filter { it.optional }

        assertEquals(5, primary.size)
        assertEquals(2, optional.size)
        assertEquals(
            listOf(
                "73_aloula_w1dqfwm",
                "73_arryadia_k2tgcj0",
                "73_arrabia_hthcj4p",
                "73_almaghribia_83tz85q",
                "73_assadissa_7b7u5n1"
            ),
            primary.map { it.streamId }
        )
        assertEquals(
            listOf("73_tamazight_tccybxt", "73_laayoune_pgagr52"),
            optional.map { it.streamId }
        )
        assertTrue(SnrtChannels.DEFAULT_CHANNELS.all { it.baseUrl.contains("/abr_corp/") })
        assertEquals("ExoPlayer", SnrtChannels.REQUIRED_HEADERS["User-Agent"])
        assertEquals("https://snrtlive.ma/", SnrtChannels.REQUIRED_HEADERS["Referer"])
    }

    @Test
    fun isSnrtStreamUrl_andExtractStreamId_detectEasyBroadcastUrls() {
        assertTrue(SnrtChannels.isSnrtStreamUrl(alAoulaBase))
        assertTrue(SnrtChannels.isSnrtStreamUrl("$alAoulaBase?token=abc"))
        assertTrue(SnrtChannels.isSnrtStreamUrl(alAoulaLegacy))
        assertFalse(SnrtChannels.isSnrtStreamUrl("https://cdn.live.easybroadcast.io/abr_corp/83_medi1tv-maghreb_jnbspmg/chunks_dvr.m3u8"))
        assertEquals("73_aloula_w1dqfwm", SnrtChannels.extractStreamId(alAoulaBase))
        assertEquals("73_aloula_w1dqfwm", SnrtChannels.extractStreamId(alAoulaLegacy))
    }

    @Test
    fun normalizeStreamUrl_andExtractTokenQueryString_behaveCorrectly() {
        assertEquals(alAoulaBase, SnrtChannels.normalizeStreamUrl(alAoulaLegacy))
        assertEquals(alAoulaBase, SnrtChannels.normalizeStreamUrl(alAoulaBase))
        assertEquals(
            "token=abc&token_path=%2Fabr_corp%2F73_aloula_w1dqfwm&expires=1700000600",
            SnrtChannels.extractTokenQueryString(
                "$alAoulaBase?token=abc&token_path=%2Fabr_corp%2F73_aloula_w1dqfwm&expires=1700000600"
            )
        )
        assertEquals(
            "token=abc",
            SnrtChannels.extractTokenQueryString("$alAoulaBase?token=abc#frag")
        )
        assertNull(SnrtChannels.extractTokenQueryString(alAoulaBase))
    }

    @Test
    fun parseTokenResponse_supportsQueryStringAndPlainFullUrl() {
        val realFormat = "token=abc123&token_path=%2Fabr_corp%2F73_aloula_w1dqfwm&expires=1700000600"
        val fromReal = SnrtChannels.parseTokenResponse(
            baseUrl = alAoulaBase,
            rawBody = realFormat,
            nowMs = fixedNow
        )
        assertNotNull(fromReal)
        assertEquals("$alAoulaBase?$realFormat", fromReal!!.resolvedUrl)
        assertEquals(1_700_000_600_000L, fromReal.expiresAtMs)

        val fromQs = SnrtChannels.parseTokenResponse(
            baseUrl = alAoulaBase,
            rawBody = "?token=abc123&expires=1700000600",
            nowMs = fixedNow
        )
        assertNotNull(fromQs)
        assertEquals("$alAoulaBase?token=abc123&expires=1700000600", fromQs!!.resolvedUrl)
        assertEquals(1_700_000_600_000L, fromQs.expiresAtMs)

        val fromBareQs = SnrtChannels.parseTokenResponse(
            baseUrl = alAoulaBase,
            rawBody = "token=xyz789&ttl=300",
            nowMs = fixedNow
        )
        assertNotNull(fromBareQs)
        assertEquals("$alAoulaBase?token=xyz789&ttl=300", fromBareQs!!.resolvedUrl)
        assertEquals(fixedNow + 300_000L, fromBareQs.expiresAtMs)

        val fullSigned = "https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8?hdnts=exp=1700000900~hmac=deadbeef"
        val fromFull = SnrtChannels.parseTokenResponse(
            baseUrl = alAoulaBase,
            rawBody = fullSigned,
            nowMs = fixedNow
        )
        assertNotNull(fromFull)
        assertEquals(fullSigned, fromFull!!.resolvedUrl)
        assertEquals(1_700_000_900_000L, fromFull.expiresAtMs)
    }

    @Test
    fun parseTokenResponse_supportsJsonVariantsAndRejectsHtml() {
        val jsonUrl = """{"status":"ok","data":{"stream_url":"https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8?token=fromjson"}}"""
        val parsedUrl = SnrtChannels.parseTokenResponse(alAoulaBase, jsonUrl, fixedNow)
        assertNotNull(parsedUrl)
        assertTrue(parsedUrl!!.resolvedUrl.endsWith("?token=fromjson"))

        val jsonToken = """{"token":"tok_abc","expires_in":180}"""
        val parsedToken = SnrtChannels.parseTokenResponse(alAoulaBase, jsonToken, fixedNow)
        assertNotNull(parsedToken)
        assertEquals("$alAoulaBase?token=tok_abc", parsedToken!!.resolvedUrl)
        assertEquals(fixedNow + 180_000L, parsedToken.expiresAtMs)

        val htmlError = "<!DOCTYPE html><html><body>403 Forbidden</body></html>"
        assertNull(SnrtChannels.parseTokenResponse(alAoulaBase, htmlError, fixedNow))
    }

    @Test
    fun parseRemoteConfigJson_readsStreamurlFieldsAndFallsBackWhenMissing() {
        val remoteJson = """
            {
              "channels": [
                {
                  "name": "Al Aoula",
                  "streamurl": "https://cdn.live.easybroadcast.io/ts_corp/73_aloula_NEWID/playlist_dvr.m3u8"
                },
                {
                  "name": "Arryadia",
                  "streamurl": "http://cdn.live.easybroadcast.io/abr_corp/73_arryadia_k2tgcj0/playlist_dvr.m3u8"
                }
              ]
            }
        """.trimIndent()

        val merged = SnrtChannels.parseRemoteConfigJson(remoteJson, SnrtChannels.DEFAULT_CHANNELS)
        val aoula = merged.first { it.id == "al_aoula" }
        assertEquals("https://cdn.live.easybroadcast.io/abr_corp/73_aloula_NEWID/playlist_dvr.m3u8", aoula.baseUrl)
        assertEquals("73_aloula_NEWID", aoula.streamId)

        val emptyJson = """{"status":"ok","channels":[]}"""
        val fallback = SnrtChannels.parseRemoteConfigJson(emptyJson, SnrtChannels.DEFAULT_CHANNELS)
        assertSame(SnrtChannels.DEFAULT_CHANNELS, fallback)
    }

    @Test
    fun buildTokenRequestUrl_encodesTargetStreamUrl() {
        val url = SnrtChannels.buildTokenRequestUrl(alAoulaBase)
        assertTrue(url.startsWith("https://token.easybroadcast.io/all?url="))
        assertTrue(url.contains("https%3A%2F%2Fcdn.live.easybroadcast.io%2Fabr_corp%2F"))
    }
}
