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
        assertEquals("tf1.fr", channels[0].tvgId)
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

    @Test
    fun parse_singleQuotedLogoAndDefaultArabicPlaylist() {
        val singleQuoted = """
            #EXTM3U
            #EXTINF:-1 tvg-logo='//cdn.example.com/2m.webp' group-title='Maroc',2M
            https://stream.example.com/2m.m3u8
        """.trimIndent()
        val parsedSingle = M3uParser.parse(singleQuoted)
        assertEquals(1, parsedSingle.size)
        assertEquals("https://cdn.example.com/2m.webp", parsedSingle[0].logoUrl)

        val defaultChannels = M3uParser.parse(com.example.data.IptvRepository.DEFAULT_PLAYLIST_M3U)
        assertEquals(17, defaultChannels.size)
        assertEquals("2M Monde (360p)", defaultChannels[0].name)
        assertEquals("2MMonde.ma@SD", defaultChannels[0].tvgId)
        assertEquals("Maroc", defaultChannels[0].groupTitle)
        assertEquals("http://www.radio2m.ma/", defaultChannels[0].referrer)
        assertEquals("2M Monde +1 (1080p)", defaultChannels[1].name)
        assertEquals("2MMonde.ma@Plus1", defaultChannels[1].tvgId)
        assertEquals("Maroc", defaultChannels[1].groupTitle)
        assertEquals("Makkah TV", defaultChannels.last().name)
        assertEquals("Makkah.sa", defaultChannels.last().tvgId)
        assertEquals("Religion", defaultChannels.last().groupTitle)
    }

    @Test
    fun parseStreaming_emitsFixedSizeBatchesAndPreservesCount() {
        val sb = StringBuilder("#EXTM3U\n")
        for (i in 1..12) {
            sb.append("#EXTINF:-1 group-title=\"G${i % 3}\",Channel $i\n")
            sb.append("https://stream.example.com/ch$i.m3u8\n")
        }
        val batchSizes = mutableListOf<Int>()
        val collected = mutableListOf<String>()
        val total = java.io.BufferedReader(java.io.StringReader(sb.toString())).use { reader ->
            M3uParser.parseStreaming(reader, batchSize = 5) { batch ->
                batchSizes += batch.size
                collected += batch.map { it.name }
            }
        }
        assertEquals(12, total)
        assertEquals(listOf(5, 5, 2), batchSizes)
        assertEquals("Channel 1", collected.first())
        assertEquals("Channel 12", collected.last())
    }
}
