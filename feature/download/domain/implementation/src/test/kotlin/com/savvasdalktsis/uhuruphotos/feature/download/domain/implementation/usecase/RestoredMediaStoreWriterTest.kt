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
package com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.usecase

import android.content.ContentResolver
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.MediaStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
class RestoredMediaStoreWriterTest {

    private val writer = RestoredMediaStoreWriter(RuntimeEnvironment.getApplication())

    @Test
    fun `writes image bytes to MediaStore DCIM Restored and finalizes pending state`() {
        val resolver = mockk<ContentResolver>(relaxed = true)
        val insertValues = slot<ContentValues>()
        val updateValues = slot<ContentValues>()
        val insertedUri = Uri.parse("content://media/external/images/media/1234")
        val output = ByteArrayOutputStream()
        val cursor = MatrixCursor(arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME)).apply {
            addRow(arrayOf("/storage/emulated/0/DCIM/Restored/photo.png", "photo.png"))
        }
        every { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, capture(insertValues)) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } returns output
        every { resolver.update(insertedUri, capture(updateValues), null, null) } returns 1
        every { resolver.query(insertedUri, any(), null, null, null) } returns cursor

        val saved = writer.saveToMediaStore(
            resolver = resolver,
            inputStream = ByteArrayInputStream(byteArrayOf(5, 6, 7)),
            destination = DownloadDestination("photo.png", "Restored/photo.png", "image/png"),
            isVideo = false,
        )

        assertEquals(1234L, saved.mediaStoreId)
        assertEquals("/storage/emulated/0/DCIM/Restored/photo.png", saved.localPath)
        assertEquals("DCIM/Restored", insertValues.captured.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals("photo.png", insertValues.captured.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertEquals("image/png", insertValues.captured.getAsString(MediaStore.MediaColumns.MIME_TYPE))
        assertEquals(1, insertValues.captured.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        assertEquals(0, updateValues.captured.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        assertArrayEquals(byteArrayOf(5, 6, 7), output.toByteArray())
    }

    @Test
    fun `deletes pending MediaStore entry when stream is empty`() {
        val resolver = mockk<ContentResolver>(relaxed = true)
        val insertedUri = Uri.parse("content://media/external/images/media/99")
        every { resolver.insert(any(), any()) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } returns ByteArrayOutputStream()

        assertThrows(IOException::class.java) {
            writer.saveToMediaStore(
                resolver = resolver,
                inputStream = ByteArrayInputStream(ByteArray(0)),
                destination = DownloadDestination("empty.jpg", "Restored/empty.jpg", "image/jpeg"),
                isVideo = false,
            )
        }

        verify(exactly = 1) { resolver.delete(insertedUri, null, null) }
    }

    @Test
    fun `saves uniquely named file in legacy public Restored directory`() {
        val dir = Files.createTempDirectory("restored-test").toFile()
        try {
            File(dir, "pic.jpg").writeBytes(byteArrayOf(1))
            val saved = writer.saveToLegacyPublicDir(
                inputStream = ByteArrayInputStream(byteArrayOf(9, 8)),
                destination = DownloadDestination("pic.jpg", "Restored/pic.jpg", "image/jpeg"),
                baseDir = dir,
            )

            assertTrue(saved.localPath.endsWith("pic_1.jpg"))
            assertArrayEquals(byteArrayOf(9, 8), File(saved.localPath).readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }
}
