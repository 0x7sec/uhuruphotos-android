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
package com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.usecase

import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedMediaInput
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

class SharedMediaStagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val underTest = SharedMediaStager(mockk())

    @Test
    fun `copies bytes into staging directory and computes 32-char lowercase md5`() {
        val dir = tempFolder.newFolder("shared_uploads")
        val input = SharedMediaInput("content://a/1", "holiday.jpg", "image/jpeg", 5L)

        val staged = underTest.stageFromStream(input, dir, -42L) {
            ByteArrayInputStream("hello".toByteArray())
        }

        assertEquals("holiday.jpg", staged.displayName)
        assertEquals(5L, staged.size)
        assertEquals("5d41402abc4b2a76b9719d911017c592", staged.md5)
        assertTrue(File(staged.filePath).exists())
        assertEquals("hello", File(staged.filePath).readText())
    }

    @Test
    fun `adds extension from mime type and sanitizes unsafe characters`() {
        assertEquals("1000012345.jpg", underTest.resolveFilename("1000012345", "image/jpeg", -1L))
        assertEquals("clip.mp4", underTest.resolveFilename("dir/../../clip", "video/mp4", -2L))
        assertEquals("VID_7.mov", underTest.resolveFilename("   ", "video/quicktime", -7L))
        assertEquals("IMG_9.png", underTest.resolveFilename("...", "image/png", -9L))
        assertEquals("a_b_c.webp", underTest.resolveFilename("a:b?c.webp", "image/webp", -3L))
    }

    @Test
    fun `deletes staged file when source is empty or stream fails`() {
        val dir = tempFolder.newFolder("shared_uploads_err")
        val input = SharedMediaInput("content://a/2", "broken.mp4", "video/mp4", 0L)

        val emptyFailure = runCatching {
            underTest.stageFromStream(input, dir, -5L) { ByteArrayInputStream(ByteArray(0)) }
        }
        val ioFailure = runCatching {
            underTest.stageFromStream(input, dir, -6L) { throw IOException("revoked") }
        }

        assertTrue(emptyFailure.isFailure)
        assertTrue(ioFailure.isFailure)
        assertFalse(File(dir, "5_broken.mp4").exists())
        assertFalse(File(dir, "6_broken.mp4").exists())
    }
}
