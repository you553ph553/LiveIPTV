package com.example

import com.example.data.M3uParser
import org.junit.Assert.assertEquals
import org.junit.Test

class M3uParserTest {

    @Test
    fun parse_extractsChannelsGroupsLogosAndVlcOptions() {
        val sample = """
            #EXTM3U
            #EXTINF:-1 tvg-id="tf1.fr" tvg-name="TF1, HD" tvg-logo="https://example.com/tf1.png" group-title="Généraliste",TF1 HD
            #EXTVLCOPT:http-user-agent=CustomAgent/2.0
            #EXTVLCOPT:http-referrer=https://example.com/
            https://stream.example.com/tf1/index.m3u8
            #EXTINF:-1,Arte
            #EXTGRP:Culture
            http://stream.example.com/arte.ts
            https://stream.example.com/raw_channel.m3u8
        """.trimIndent()

        val channels = M3uParser.parse(sample)
        assertEquals(3, channels.size)

        assertEquals("TF1 HD", channels[0].name)
        assertEquals("Généraliste", channels[0].groupTitle)
        assertEquals("https://example.com/tf1.png", channels[0].logoUrl)
        assertEquals("CustomAgent/2.0", channels[0].userAgent)
        assertEquals("https://example.com/", channels[0].referrer)
        assertEquals("https://stream.example.com/tf1/index.m3u8", channels[0].streamUrl)

        assertEquals("Arte", channels[1].name)
        assertEquals("Culture", channels[1].groupTitle)
        assertEquals("http://stream.example.com/arte.ts", channels[1].streamUrl)

        assertEquals("raw_channel.m3u8", channels[2].name)
        assertEquals("Sans groupe", channels[2].groupTitle)
    }

    @Test
    fun inferPlaylistNameFromUrl_stripsExtension() {
        assertEquals(
            "french channels",
            M3uParser.inferPlaylistNameFromUrl("https://iptv.example.org/lists/french_channels.m3u8?token=abc")
        )
    }
}
