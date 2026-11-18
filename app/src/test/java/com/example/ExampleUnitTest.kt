package com.example

import com.example.data.model.DetailResponse
import com.example.data.model.StreamResponse
import com.example.data.model.StreamSource
import com.example.player.SubtitleDelayProcessor
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `gson parses real moviebox detail and stream responses`() {
        val detailJson = """
            {
              "subject_id": "5074096615720375064",
              "title": "The Lord of the Rings: The Rings of Power",
              "subject_type": 2,
              "type": "Series",
              "duration": "",
              "imdb_rating": "6.8",
              "dubs": [{"subject_id": "5074096615720375064", "lang_name": "Original Audio", "language": null}]
            }
        """.trimIndent()
        val detail = Gson().fromJson(detailJson, DetailResponse::class.java)
        assertTrue(detail.isSeries)
        assertEquals("6.8", detail.imdbRating)
        assertEquals(1, detail.dubs?.size)

        val streamJson = """
            {
              "subject_id": "8906247916759695608",
              "season": 0,
              "episode": 0,
              "count": 1,
              "streams": [{
                "source": "Web CDN",
                "format": "MP4",
                "quality": "1080p",
                "quality_value": 1080,
                "url": "https://bcdnxw.hakunaymatata.com/resource/a.mp4",
                "size_mb": 4944.2,
                "codec": "h264",
                "headers": {"User-Agent": "Mozilla/5.0"}
              }]
            }
        """.trimIndent()
        val streamResp = Gson().fromJson(streamJson, StreamResponse::class.java)
        assertEquals(1080, streamResp.streams.first().qualityValue)
        assertEquals("1080p", streamResp.streams.first().normalizedQualityLabel)
        assertEquals("bcdnxw.hakunaymatata.com", streamResp.streams.first().cdnHost)
        assertFalse(streamResp.streams.first().isStubStream)
    }

    @Test
    fun `stream source detects 23s macdn update stub`() {
        val stub = StreamSource(
            source = "Mobile Native CDN",
            format = "MP4",
            quality = "1080p",
            qualityValue = 1080,
            url = "https://macdn.aoneroom.com/other/2026/10/10/8abc.mp4",
            sizeMb = 0.8,
            durationSec = 23
        )
        assertTrue(stub.isStubStream)
        assertEquals("macdn.aoneroom.com", stub.cdnHost)
    }

    @Test
    fun `subtitle delay processor shifts srt timestamps`() {
        val sampleSrt = "1\n00:00:01,500 --> 00:00:03,000\nHello\n"
        val shiftedForward = SubtitleDelayProcessor.shiftTimestamps(sampleSrt, 1500L, isVtt = false)
        assertTrue(shiftedForward.contains("00:00:03,000 --> 00:00:04,500"))

        val shiftedBackClamped = SubtitleDelayProcessor.shiftTimestamps(sampleSrt, -2000L, isVtt = false)
        assertTrue(shiftedBackClamped.contains("00:00:00,000 --> 00:00:01,000"))
    }
}
