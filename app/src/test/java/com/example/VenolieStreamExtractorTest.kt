package com.example

import com.example.data.VenolieStreamExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VenolieStreamExtractorTest {

    @Test
    fun candidatePageUrls_includesBothHttpsAndHttp() {
        val fromHttp = VenolieStreamExtractor.candidatePageUrls("http://venolie.com/navo/view/p/al-oulatv.php")
        assertEquals(
            listOf(
                "https://venolie.com/navo/view/p/al-oulatv.php",
                "http://venolie.com/navo/view/p/al-oulatv.php"
            ),
            fromHttp
        )

        val fromHttps = VenolieStreamExtractor.candidatePageUrls("https://venolie.com/navo/view/p/al-oulatv.php")
        assertEquals(2, fromHttps.size)
        assertTrue(fromHttps.any { it.startsWith("https://") })
        assertTrue(fromHttps.any { it.startsWith("http://") })
    }

    @Test
    fun isJsChallengeHtml_detectsImunifyChallenge() {
        val challenge = "<html><title>One moment, please...</title><script>var f='wsidchk';</script></html>"
        assertTrue(VenolieStreamExtractor.isJsChallengeHtml(challenge))

        val normal = "<html><body><iframe id=\"PlayerBox\" src=\"https://snrt.player.easybroadcast.io/events/73_aloula_w1dqfwm\"></iframe></body></html>"
        assertFalse(VenolieStreamExtractor.isJsChallengeHtml(normal))
    }

    @Test
    fun extractIframeUrl_prefersPlayerBoxAndIgnoresAds() {
        val html = """
            <html>
              <body>
                <iframe src="https://doubleclick.net/ad"></iframe>
                <iframe id="PlayerBox" src="https://snrt.player.easybroadcast.io/events/73_aloula_w1dqfwm" class="player-iframe"></iframe>
              </body>
            </html>
        """.trimIndent()
        assertEquals(
            "https://snrt.player.easybroadcast.io/events/73_aloula_w1dqfwm",
            VenolieStreamExtractor.extractIframeUrl(html, "https://venolie.com/navo/view/p/al-oulatv.php")
        )
    }

    @Test
    fun extractDirectStreamUrl_findsEscapedM3u8AndMpd() {
        val escapedJson = """{"src":"https:\/\/cdn.example.com\/live\/aloula.m3u8?token=abc123"}"""
        assertEquals(
            "https://cdn.example.com/live/aloula.m3u8?token=abc123",
            VenolieStreamExtractor.extractDirectStreamUrl(escapedJson)
        )

        val dashHtml = """<script>var url = "https://cdn.example.com/live/stream.mpd";</script>"""
        assertEquals(
            "https://cdn.example.com/live/stream.mpd",
            VenolieStreamExtractor.extractDirectStreamUrl(dashHtml)
        )

        assertNull(VenolieStreamExtractor.extractDirectStreamUrl("<html><body>No stream</body></html>"))
    }

    @Test
    fun extractEasyBroadcastStreamId_parsesEventsAndCorpUrls() {
        assertEquals(
            "73_aloula_w1dqfwm",
            VenolieStreamExtractor.extractEasyBroadcastStreamId("https://snrt.player.easybroadcast.io/events/73_aloula_w1dqfwm")
        )
        assertEquals(
            "73_aloula_w1dqfwm",
            VenolieStreamExtractor.extractEasyBroadcastStreamId("https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8")
        )
        assertNull(VenolieStreamExtractor.extractEasyBroadcastStreamId("https://example.com/video.m3u8"))
    }

    @Test
    fun securityHelpers_blockAdsUnsafeSchemesAndForeignHosts() {
        assertTrue(VenolieStreamExtractor.isAdUrl("https://n6wxm.com/vignette.min.js"))
        assertTrue(VenolieStreamExtractor.isAdUrl("https://venolie.com/navo/files/histats.js"))
        assertTrue(VenolieStreamExtractor.isAdUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertFalse(VenolieStreamExtractor.isAdUrl("https://snrt.player.easybroadcast.io/events/73_aloula_w1dqfwm"))

        assertTrue(VenolieStreamExtractor.isAllowedPlayerHost("https://venolie.com/navo/view/p/al-oulatv.php"))
        assertTrue(VenolieStreamExtractor.isAllowedPlayerHost("https://snrt.player.easybroadcast.io/events/73_aloula_w1dqfwm"))
        assertTrue(VenolieStreamExtractor.isAllowedPlayerHost("https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8"))
        assertFalse(VenolieStreamExtractor.isAllowedPlayerHost("https://evil-ads.example/pop"))

        assertTrue(VenolieStreamExtractor.isSafeHttpUrl("http://venolie.com/"))
        assertTrue(VenolieStreamExtractor.isSafeHttpUrl("https://venolie.com/"))
        assertFalse(VenolieStreamExtractor.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(VenolieStreamExtractor.isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(VenolieStreamExtractor.isSafeHttpUrl("data:text/html,<script>x</script>"))
    }

    @Test
    fun detectPlayerLibrary_identifiesCommonPlayers() {
        assertEquals(
            VenolieStreamExtractor.DEFAULT_PLAYER_LIBRARY,
            VenolieStreamExtractor.detectPlayerLibrary("https://libs.easybroadcast.io/assets/js/eblib/hls1/latest/eblib.bundle.js")
        )
        assertEquals("hls.js", VenolieStreamExtractor.detectPlayerLibrary("<script src='/hls.min.js'></script>"))
        assertEquals("JW Player", VenolieStreamExtractor.detectPlayerLibrary("jwplayer('p').setup({})"))
    }
}
