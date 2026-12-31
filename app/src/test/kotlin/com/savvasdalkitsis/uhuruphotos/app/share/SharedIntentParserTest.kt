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
package com.savvasdalkitsis.uhuruphotos.app.share

import android.app.Application
import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SharedIntentParserTest {

    private val underTest = SharedIntentParser()

    private fun cursor(name: String?, size: Long?): MatrixCursor =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply {
            addRow(arrayOf<Any?>(name, size))
        }

    @Test
    fun `parses single shared image with metadata as media`() {
        val uri = Uri.parse("content://provider/image/1")
        val resolver: ContentResolver = mockk {
            every { query(uri, any(), null, null, null) } returns cursor("beach.jpg", 2_097_152L)
            every { getType(uri) } returns "image/jpeg"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
        }

        val parsed = underTest.parse(intent, resolver)

        assertEquals(0, parsed.skippedCount)
        assertEquals(1, parsed.items.size)
        assertEquals("beach.jpg", parsed.items.first().displayName)
        assertEquals("image/jpeg", parsed.items.first().mimeType)
        assertEquals(2_097_152L, parsed.items.first().sizeBytes)
        assertTrue(parsed.items.first().isMedia)
        assertFalse(parsed.items.first().isVideo)
    }

    @Test
    fun `parses mixed media and non-media shares, deduplicates clipData, and classifies each`() {
        val photoUri = Uri.parse("content://provider/1")
        val videoUri = Uri.parse("content://provider/2")
        val pdfUri = Uri.parse("content://provider/3")
        val resolver: ContentResolver = mockk {
            every { query(photoUri, any(), null, null, null) } returns cursor("pic.png", 500L)
            every { query(videoUri, any(), null, null, null) } returns cursor("movie.mp4", 4_000_000L)
            every { query(pdfUri, any(), null, null, null) } returns cursor("doc.pdf", 1200L)
            every { getType(photoUri) } returns "application/octet-stream"
            every { getType(videoUri) } returns "video/mp4"
            every { getType(pdfUri) } returns "application/pdf"
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(photoUri, pdfUri))
            clipData = ClipData.newRawUri("share", photoUri).apply {
                addItem(ClipData.Item(videoUri))
            }
        }

        val parsed = underTest.parse(intent, resolver)

        assertEquals(0, parsed.skippedCount)
        assertEquals(listOf("pic.png", "doc.pdf", "movie.mp4"), parsed.items.map { it.displayName })
        assertEquals(listOf("image/png", "application/pdf", "video/mp4"), parsed.items.map { it.mimeType })
        assertEquals(listOf(true, false, true), parsed.items.map { it.isMedia })
        assertEquals(listOf(false, false, true), parsed.items.map { it.isVideo })
    }

    @Test
    fun `parses non-media archive or unknown extension as UP Files item`() {
        val zipUri = Uri.parse("content://provider/archive.zip")
        val resolver: ContentResolver = mockk {
            every { query(zipUri, any(), null, null, null) } returns cursor("backup.zip", 10_000L)
            every { getType(zipUri) } returns "application/octet-stream"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_STREAM, zipUri)
        }

        val parsed = underTest.parse(intent, resolver)

        assertEquals(1, parsed.items.size)
        assertEquals("backup.zip", parsed.items.first().displayName)
        assertFalse(parsed.items.first().isMedia)
        assertFalse(parsed.items.first().isVideo)
    }

    @Test
    fun `handles unreadable metadata provider and formats byte sizes`() {
        val uri = Uri.parse("content://provider/42")
        val resolver: ContentResolver = mockk {
            every { query(uri, any(), null, null, null) } throws SecurityException("denied")
            every { getType(uri) } returns null
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
        }

        val parsed = underTest.parse(intent, resolver)

        assertEquals(1, parsed.items.size)
        assertEquals("42", parsed.items.first().displayName)
        assertTrue(parsed.items.first().isMedia)
        assertTrue(parsed.items.first().isVideo)
        assertEquals("", SharedIntentParser.formatByteSize(0L))
        assertEquals("512 B", SharedIntentParser.formatByteSize(512L))
        assertEquals("2.0 MB", SharedIntentParser.formatByteSize(2L * 1024 * 1024))
    }

    @Test
    fun `returns empty for null or non-send intents`() {
        val resolver: ContentResolver = mockk()

        assertEquals(ParsedSharedMedia(emptyList(), 0), underTest.parse(null, resolver))
        assertEquals(ParsedSharedMedia(emptyList(), 0), underTest.parse(Intent(Intent.ACTION_VIEW), resolver))
    }
}
