/*
Copyright 2026 Savvas Dalkitsis

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
 */
package com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.service.http.response

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteMediaOcrCodecTest {

    private val moshi = Moshi.Builder().build()

    @Test
    fun `parses LibrePhotos ocr json and round trips through database encoding`() {
        val raw = """
            {
              "text": "Invoice #42\nTotal: $99.00",
              "blocks": [
                {
                  "text": "Invoice #42",
                  "box": [[0.1, 0.2], [0.5, 0.2], [0.5, 0.3], [0.1, 0.3]],
                  "confidence": 0.98
                },
                {
                  "text": "Total: $99.00",
                  "box": [[0.1, 0.4], [0.6, 0.42], [0.6, 0.52], [0.1, 0.5]],
                  "confidence": 0.94
                }
              ]
            }
        """.trimIndent()
        val parsed = moshi.adapter(RemoteMediaOcrResponse::class.java).fromJson(raw)

        val encoded = RemoteMediaOcrCodec.encode(parsed)
        assertNotNull(encoded)

        val decoded = RemoteMediaOcrCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals("Invoice #42\nTotal: $99.00", decoded!!.fullText)
        assertEquals(2, decoded.blocks.size)
        assertEquals(0, decoded.blocks[0].id)
        assertEquals("Invoice #42", decoded.blocks[0].text)
        assertEquals(0.1f, decoded.blocks[0].topLeft.x, 0.0001f)
        assertEquals(0.2f, decoded.blocks[0].topLeft.y, 0.0001f)
        assertEquals(0.5f, decoded.blocks[0].topRight.x, 0.0001f)
        assertEquals(0.3f, decoded.blocks[0].bottomRight.y, 0.0001f)
        assertEquals(0.98f, decoded.blocks[0].confidence!!, 0.0001f)
        assertEquals(1, decoded.blocks[1].id)
        assertEquals("Total: $99.00", decoded.blocks[1].text)
    }

    @Test
    fun `filters out malformed zero area and blank blocks while keeping valid ones`() {
        val response = RemoteMediaOcrResponse(
            text = "  ",
            blocks = listOf(
                RemoteMediaOcrBlockResponse(
                    text = "   ",
                    box = listOf(listOf(0.0, 0.0), listOf(0.2, 0.0), listOf(0.2, 0.1), listOf(0.0, 0.1)),
                ),
                RemoteMediaOcrBlockResponse(
                    text = "Too few points",
                    box = listOf(listOf(0.0, 0.0), listOf(0.2, 0.0)),
                ),
                RemoteMediaOcrBlockResponse(
                    text = "Zero width",
                    box = listOf(listOf(0.2, 0.2), listOf(0.2, 0.2), listOf(0.2, 0.3), listOf(0.2, 0.3)),
                ),
                RemoteMediaOcrBlockResponse(
                    text = "Infinite coordinate",
                    box = listOf(listOf(Double.NaN, 0.1), listOf(0.5, 0.1), listOf(0.5, 0.2), listOf(0.1, 0.2)),
                ),
                RemoteMediaOcrBlockResponse(
                    text = "Valid line",
                    box = listOf(listOf(0.1, 0.1), listOf(0.4, 0.1), listOf(0.4, 0.2), listOf(0.1, 0.2)),
                    confidence = Double.NaN,
                ),
            ),
        )

        val decoded = RemoteMediaOcrCodec.toDomainModel(response)

        assertNotNull(decoded)
        assertEquals("Valid line", decoded!!.fullText)
        assertEquals(1, decoded.blocks.size)
        assertEquals("Valid line", decoded.blocks[0].text)
        assertNull(decoded.blocks[0].confidence)
    }

    @Test
    fun `preserves text only ocr response when blocks are missing`() {
        val response = RemoteMediaOcrResponse(text = "Plain receipt text", blocks = emptyList())

        val encoded = RemoteMediaOcrCodec.encode(response)
        val decoded = RemoteMediaOcrCodec.decode(encoded)

        assertNotNull(decoded)
        assertEquals("Plain receipt text", decoded!!.fullText)
        assertTrue(decoded.hasText)
        assertEquals(false, decoded.hasBlocks)
    }

    @Test
    fun `returns null for empty null or invalid json`() {
        assertNull(RemoteMediaOcrCodec.encode(null))
        assertNull(RemoteMediaOcrCodec.encode(RemoteMediaOcrResponse(text = "  ", blocks = emptyList())))
        assertNull(RemoteMediaOcrCodec.decode(null))
        assertNull(RemoteMediaOcrCodec.decode("   "))
        assertNull(RemoteMediaOcrCodec.decode("{invalid json"))
    }
}
