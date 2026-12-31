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
package com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.implementation.service

import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore.Images
import android.provider.MediaStore.Video
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.implementation.model.MediaStoreContentUriResolver
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import org.joda.time.LocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LocalMediaServiceTest {

    private val underTest = LocalMediaService(mockk(), mockk())

    @Before
    fun setUp() {
        mockkObject(MediaStoreContentUriResolver)
        every { MediaStoreContentUriResolver.getContentUriForItem(any(), any()) } returns mockk<Uri>()
    }

    @After
    fun tearDown() {
        unmockkObject(MediaStoreContentUriResolver)
    }

    private fun videoRow(
        dateTaken: Long,
        dateAddedInSeconds: Long,
        dateModifiedInSeconds: Long = 0,
        displayName: String = "video.mp4",
    ): Cursor = mockk(relaxed = true) {
        every { getColumnIndexOrThrow(Video.Media.DISPLAY_NAME) } returns DISPLAY_NAME
        every { getColumnIndexOrThrow(Video.Media.DATE_TAKEN) } returns DATE_TAKEN
        every { getColumnIndexOrThrow(Video.Media.DATE_ADDED) } returns DATE_ADDED
        every { getColumnIndex(Video.Media.DATE_MODIFIED) } returns DATE_MODIFIED
        every { getString(DISPLAY_NAME) } returns displayName
        every { getLong(DATE_TAKEN) } returns dateTaken
        every { getLong(DATE_ADDED) } returns dateAddedInSeconds
        every { getLong(DATE_MODIFIED) } returns dateModifiedInSeconds
    }

    @Test
    fun `uses the date a video was taken`() {
        val video = underTest.videoRowHandler(videoRow(dateTaken = 1_700_000_123_000, dateAddedInSeconds = 1))

        assertEquals(1_700_000_123_000, video.dateTaken)
    }

    @Test
    fun `falls back to the added date of a video in milliseconds`() {
        val video = underTest.videoRowHandler(videoRow(dateTaken = 0, dateAddedInSeconds = 1_700_000_000))

        assertEquals(1_700_000_000_000, video.dateTaken)
    }

    @Test
    fun `prefers date modified over newer date added when date taken is missing`() {
        val video = underTest.videoRowHandler(
            videoRow(
                dateTaken = 0,
                dateAddedInSeconds = 1_798_600_000,
                dateModifiedInSeconds = 1_700_000_000,
            )
        )

        assertEquals(1_700_000_000_000, video.dateTaken)
    }

    @Test
    fun `normalizes date taken stored in seconds instead of milliseconds`() {
        val video = underTest.videoRowHandler(
            videoRow(
                dateTaken = 1_700_000_000,
                dateAddedInSeconds = 1_798_600_000,
            )
        )

        assertEquals(1_700_000_000_000, video.dateTaken)
    }

    @Test
    fun `ignores bogus 1971 date taken in favour of filename date`() {
        val video = underTest.videoRowHandler(
            videoRow(
                dateTaken = 31_536_000_000,
                dateAddedInSeconds = 1_798_600_000,
                displayName = "VID-20260501-WA0008.mp4",
            )
        )

        assertEquals(LocalDateTime(2026, 5, 1, 0, 0, 0).toDateTime().millis, video.dateTaken)
    }

    @Test
    fun `extracts date from WhatsApp and timestamp filenames when date taken is missing`() {
        val whatsapp = underTest.videoRowHandler(
            videoRow(
                dateTaken = 0,
                dateAddedInSeconds = 1_798_600_000,
                dateModifiedInSeconds = 1_798_600_000,
                displayName = "IMG-20261018-WA0004.jpg",
            )
        )
        val camera = underTest.videoRowHandler(
            videoRow(
                dateTaken = 0,
                dateAddedInSeconds = 1_798_600_000,
                displayName = "IMG_20240404_231737_856.jpg",
            )
        )
        val compact = underTest.videoRowHandler(
            videoRow(
                dateTaken = 0,
                dateAddedInSeconds = 1_798_600_000,
                displayName = "IMG20261231093013.jpg",
            )
        )
        val screenshot = underTest.videoRowHandler(
            videoRow(
                dateTaken = 0,
                dateAddedInSeconds = 1_798_600_000,
                displayName = "Screenshot_2024-03-20-02-40-00-184.jpg",
            )
        )
        val camScanner = underTest.videoRowHandler(
            videoRow(
                dateTaken = 0,
                dateAddedInSeconds = 1_798_600_000,
                displayName = "CamScanner_02-11-2024_18.28_1.jpg",
            )
        )
        val epoch = underTest.videoRowHandler(
            videoRow(
                dateTaken = 0,
                dateAddedInSeconds = 1_798_600_000,
                displayName = "1697031401631.jpg",
            )
        )

        assertEquals(LocalDateTime(2026, 10, 18, 0, 0, 0).toDateTime().millis, whatsapp.dateTaken)
        assertEquals(LocalDateTime(2024, 4, 4, 23, 17, 37).toDateTime().millis, camera.dateTaken)
        assertEquals(LocalDateTime(2026, 12, 31, 9, 30, 13).toDateTime().millis, compact.dateTaken)
        assertEquals(LocalDateTime(2024, 3, 20, 2, 40, 0).toDateTime().millis, screenshot.dateTaken)
        assertEquals(LocalDateTime(2024, 2, 11, 18, 28, 0).toDateTime().millis, camScanner.dateTaken)
        assertEquals(1_697_031_401_631L, epoch.dateTaken)
    }

    @Test
    fun `resolves photo rows and handles invalid filename dates and pre-1972 fallbacks`() {
        val photoCursor = mockk<Cursor>(relaxed = true) {
            every { getColumnIndexOrThrow(Images.Media.DISPLAY_NAME) } returns DISPLAY_NAME
            every { getColumnIndexOrThrow(Images.Media.DATE_TAKEN) } returns DATE_TAKEN
            every { getColumnIndexOrThrow(Images.Media.DATE_ADDED) } returns DATE_ADDED
            every { getColumnIndex(Images.Media.DATE_MODIFIED) } returns DATE_MODIFIED
            every { getString(DISPLAY_NAME) } returns "IMG-20260230-WA0001.jpg"
            every { getLong(DATE_TAKEN) } returns 0L
            every { getLong(DATE_ADDED) } returns 1_700_000_000L
            every { getLong(DATE_MODIFIED) } returns 1_798_600_000L
        }
        val photo = underTest.photoRowHandler(photoCursor)

        assertEquals(1_700_000_000_000L, photo.dateTaken)
        assertEquals(null, LocalMediaDateResolver.parseFilenameDateMillis("1000590169.jpg"))
        assertEquals(500L, LocalMediaDateResolver.resolveFromMediaStore("photo.jpg", 500L, 0L, 0L))
        assertEquals(2000L, LocalMediaDateResolver.resolveFromMediaStore("photo.jpg", 0L, 2L, 0L))
        assertEquals(3000L, LocalMediaDateResolver.resolveFromMediaStore("photo.jpg", 0L, 0L, 3L))
    }

    private companion object {
        const val DATE_TAKEN = 1
        const val DATE_ADDED = 2
        const val DATE_MODIFIED = 3
        const val DISPLAY_NAME = 4
    }
}
