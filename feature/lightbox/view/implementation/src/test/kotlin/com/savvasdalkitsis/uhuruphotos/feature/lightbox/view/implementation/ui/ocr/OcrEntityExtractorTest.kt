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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrEntityExtractorTest {

    @Test
    fun `extracts urls emails and phone numbers while skipping dates`() {
        val text = """
            Visit https://librephotos.com/docs. or www.example.org/help,
            Contact support@example.org for invoice 2026-12-31.
            Call +92 300 1234567 or 042-111-2222.
        """.trimIndent()

        val entities = OcrEntityExtractor.extract(text)

        assertEquals(
            listOf(
                OcrEntity(OcrEntityType.URL, "librephotos.com/docs", "https://librephotos.com/docs"),
                OcrEntity(OcrEntityType.URL, "www.example.org/help", "https://www.example.org/help"),
                OcrEntity(OcrEntityType.EMAIL, "support@example.org", "mailto:support@example.org"),
                OcrEntity(OcrEntityType.PHONE, "+92 300 1234567", "tel:+923001234567"),
                OcrEntity(OcrEntityType.PHONE, "042-111-2222", "tel:0421112222"),
            ),
            entities,
        )
    }

    @Test
    fun `deduplicates repeated entities and returns empty for plain text`() {
        val repeated = OcrEntityExtractor.extract("https://a.test https://A.TEST")
        assertEquals(1, repeated.size)
        assertTrue(OcrEntityExtractor.extract("Just plain caption text 123").isEmpty())
    }

    @Test
    fun `does not treat multiline exam scores or space separated table numbers as phone numbers`() {
        val marksTable = """
            200
            76
            74
            150
            200
            65
            11
            74
            10
            160
            200 57 19 68 12 156
            200 76 150
            100 50 100 50
            12-05-2026
            123456789012345678
        """.trimIndent()

        assertTrue(OcrEntityExtractor.extract(marksTable).isEmpty())
    }

    @Test
    fun `keeps valid space separated phone numbers`() {
        val entities = OcrEntityExtractor.extract("Mobile 0300 1234567 or office (042) 111 2222")

        assertEquals(
            listOf(
                OcrEntity(OcrEntityType.PHONE, "0300 1234567", "tel:03001234567"),
                OcrEntity(OcrEntityType.PHONE, "(042) 111 2222", "tel:0421112222"),
            ),
            entities,
        )
    }
}
