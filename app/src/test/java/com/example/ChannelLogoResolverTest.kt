package com.example

import com.example.data.ChannelLogoResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelLogoResolverTest {

    @Test
    fun normalizeLogoUrl_handlesSchemesAndInvalidValues() {
        assertEquals(
            "https://cdn.example.com/2m.png",
            ChannelLogoResolver.normalizeLogoUrl("  //cdn.example.com/2m.png  ")
        )
        assertEquals(
            "https://t0.gstatic.com/images?q=tbn:ANd9GcTest",
            ChannelLogoResolver.normalizeLogoUrl("http://t0.gstatic.com/images?q=tbn:ANd9GcTest")
        )
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/2m.svg",
            ChannelLogoResolver.normalizeLogoUrl("http://upload.wikimedia.org/wikipedia/commons/2m.svg")
        )
        assertNull(ChannelLogoResolver.normalizeLogoUrl(""))
        assertNull(ChannelLogoResolver.normalizeLogoUrl("null"))
        assertNull(ChannelLogoResolver.normalizeLogoUrl("ftp://example.com/logo.png"))
    }

    @Test
    fun normalizeChannelKey_andCompactSlug_distinguishPlusChannels() {
        assertEquals("mbc 1", ChannelLogoResolver.normalizeChannelKey("MBC 1 [HD]"))
        assertEquals("al jazeera arabic", ChannelLogoResolver.normalizeChannelKey("Al Jazeera Arabic (FHD)"))
        assertEquals("mbcdramaplus", ChannelLogoResolver.compactSlug("MBC Drama+"))
        assertEquals("mbcdrama", ChannelLogoResolver.compactSlug("MBC Drama"))
    }

    @Test
    fun parseGoogleImagesHtml_extractsStaticTbnDirectAndSvgLogos() {
        val sampleHtml = """
            <html>
            <img src="http://t1.gstatic.com/images?q=tbn:ANd9GcStatic123&amp;s" />
            <img src="https://www.google.com/images/branding/googlelogo/1x/googlelogo_color_272x92dp.png">
            <script>
            var data = [
                ["https:\/\/upload.wikimedia.org\/wikipedia\/commons\/2M_logo.svg", 500, 500],
                ["https:\/\/cdn.tv.example\/logos\/2m_maroc.png?w=400\u0026h=400", 400, 400],
                ["https:\/\/encrypted-tbn0.gstatic.com\/images?q=tbn:ANd9GcTest123\u0026usqp=CAU", 225, 225]
            ];
            </script>
            </html>
        """.trimIndent()

        val urls = ChannelLogoResolver.parseGoogleImagesHtml(sampleHtml)
        assertTrue(urls.contains("https://t1.gstatic.com/images?q=tbn:ANd9GcStatic123&s"))
        assertTrue(urls.contains("https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTest123&usqp=CAU"))
        assertTrue(urls.contains("https://cdn.tv.example/logos/2m_maroc.png?w=400&h=400"))
        assertTrue(urls.contains("https://upload.wikimedia.org/wikipedia/commons/2M_logo.svg"))
        assertFalse(urls.any { it.contains("googlelogo") })
    }

    @Test
    fun parseDuckDuckGoJson_andBingHtml_extractThumbnailsAndImages() {
        val ddgJson = """
            {"results":[{"thumbnail":"https://tse1.mm.bing.net/th?id=OIP.ddg1","image":"https://example.com/2m.png"}]}
        """.trimIndent()
        val ddgUrls = ChannelLogoResolver.parseDuckDuckGoJson(ddgJson)
        assertEquals(
            listOf("https://tse1.mm.bing.net/th?id=OIP.ddg1", "https://example.com/2m.png"),
            ddgUrls
        )

        val bingHtml = """
            <a m="{&quot;murl&quot;:&quot;https://img.example.org/mbc1.webp&quot;}" />
            <img src="https://tse2.mm.bing.net/th?id=OIP.xyz123&pid=Api" />
        """.trimIndent()
        val bingUrls = ChannelLogoResolver.parseBingImagesHtml(bingHtml)
        assertTrue(bingUrls.contains("https://img.example.org/mbc1.webp"))
        assertTrue(bingUrls.contains("https://tse2.mm.bing.net/th?id=OIP.xyz123&pid=Api"))
    }

    @Test
    fun parseWikipediaAndWikimediaAndIptvOrgJson_prioritizesRasterAndKeepsSvg() {
        val wikiJson = """
            {"query":{"pages":{"10":{"thumbnail":{"source":"https://upload.wikimedia.org/wikipedia/en/thumb/2/2m.png/320px-2m.png"}}}}}
        """.trimIndent()
        assertEquals(
            listOf("https://upload.wikimedia.org/wikipedia/en/thumb/2/2m.png/320px-2m.png"),
            ChannelLogoResolver.parseWikipediaPageImagesJson(wikiJson)
        )

        val commonsJson = """
            {"query":{"pages":{"1":{"imageinfo":[{"thumburl":"https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/2M.svg/320px-2M.svg.png","url":"https://upload.wikimedia.org/wikipedia/commons/a/ab/2M.svg"}]}}}}
        """.trimIndent()
        val commonsUrls = ChannelLogoResolver.parseWikimediaCommonsJson(commonsJson)
        assertEquals(
            listOf(
                "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/2M.svg/320px-2M.svg.png",
                "https://upload.wikimedia.org/wikipedia/commons/a/ab/2M.svg"
            ),
            commonsUrls
        )

        val iptvOrgJson = """
            [
              {"channel":"2M.ma","in_use":true,"format":"SVG","url":"https://example.com/2m.svg"},
              {"channel":"2M.ma","in_use":true,"format":"PNG","url":"https://i.imgur.com/2m.png"},
              {"channel":"Medi1TV.ma","in_use":true,"format":"SVG","url":"https://upload.wikimedia.org/medi1.svg"},
              {"channel":"MBCDramaPlus.sa","in_use":true,"format":"PNG","url":"https://i.imgur.com/mbcdramaplus.png"}
            ]
        """.trimIndent()
        val index = ChannelLogoResolver.parseIptvOrgLogosIndex(iptvOrgJson)
        assertEquals(
            listOf("https://i.imgur.com/2m.png", "https://example.com/2m.svg"),
            index.byExactId["2m.ma"]
        )
        assertEquals(listOf("https://upload.wikimedia.org/medi1.svg"), index.byExactId["medi1tv.ma"])
        assertEquals(listOf("https://i.imgur.com/mbcdramaplus.png"), index.bySlug["mbcdramaplus"])

        val channelsJson = """
            [{"id":"AlJazeeraMubasher.qa","name":"Al Jazeera Mubasher","alt_names":["Al Jazeera Mubashir"]}]
        """.trimIndent()
        val channelMap = ChannelLogoResolver.parseIptvOrgChannelsJson(channelsJson)
        assertEquals("AlJazeeraMubasher.qa", channelMap["aljazeeramubashir"])
    }
}
