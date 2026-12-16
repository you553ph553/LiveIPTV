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
            "http://example.com/logo.webp",
            ChannelLogoResolver.normalizeLogoUrl("http://example.com/logo.webp")
        )
        assertNull(ChannelLogoResolver.normalizeLogoUrl(""))
        assertNull(ChannelLogoResolver.normalizeLogoUrl("null"))
        assertNull(ChannelLogoResolver.normalizeLogoUrl("ftp://example.com/logo.png"))
    }

    @Test
    fun normalizeChannelKey_stripsTagsAndQualities() {
        assertEquals("mbc 1", ChannelLogoResolver.normalizeChannelKey("MBC 1 [HD]"))
        assertEquals("al jazeera arabic", ChannelLogoResolver.normalizeChannelKey("Al Jazeera Arabic (FHD)"))
    }

    @Test
    fun parseGoogleImagesHtml_extractsLogosAndFiltersChromeAndSvg() {
        val sampleHtml = """
            <html>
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
        assertTrue(urls.contains("https://cdn.tv.example/logos/2m_maroc.png?w=400&h=400"))
        assertTrue(urls.contains("https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTest123&usqp=CAU"))
        assertFalse(urls.any { it.contains(".svg") })
        assertFalse(urls.any { it.contains("googlelogo") })
    }

    @Test
    fun parseBingImagesHtml_extractsMurlAndThumbnails() {
        val sampleHtml = """
            <a m="{&quot;murl&quot;:&quot;https://img.example.org/mbc1.webp&quot;}" />
            <img src="https://tse2.mm.bing.net/th?id=OIP.xyz123&pid=Api" />
        """.trimIndent()

        val urls = ChannelLogoResolver.parseBingImagesHtml(sampleHtml)
        assertTrue(urls.contains("https://img.example.org/mbc1.webp"))
        assertTrue(urls.contains("https://tse2.mm.bing.net/th?id=OIP.xyz123&pid=Api"))
    }

    @Test
    fun parseWikipediaJson_extractsRasterThumbnail() {
        val json = """
            {"query":{"pages":{"123":{"title":"2M TV","thumbnail":{"source":"https://upload.wikimedia.org/wikipedia/en/thumb/a/ab/2M_TV.png/320px-2M_TV.png"}}}}}
        """.trimIndent()

        val urls = ChannelLogoResolver.parseWikipediaJson(json)
        assertEquals(
            listOf("https://upload.wikimedia.org/wikipedia/en/thumb/a/ab/2M_TV.png/320px-2M_TV.png"),
            urls
        )
    }
}
