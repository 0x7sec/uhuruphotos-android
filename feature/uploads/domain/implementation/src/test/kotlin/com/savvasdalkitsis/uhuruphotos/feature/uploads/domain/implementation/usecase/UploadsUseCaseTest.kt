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
package com.savvasdalkitsis.uhuruphotos.feature.uploads.domain.implementation.usecase

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalMediaItem
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.processing.domain.api.model.Processing
import com.savvasdalkitsis.uhuruphotos.feature.processing.domain.api.model.ProcessingItem
import com.savvasdalkitsis.uhuruphotos.feature.processing.domain.api.usecase.ProcessingUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.CurrentUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadStatus
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadStatus.Failed
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadStatus.InQueue
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadStatus.Processing as ProcessingStatus
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadStatus.Uploading
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class UploadsUseCaseTest {

    private val localMediaUseCase: LocalMediaUseCase = mockk {
        coEvery { getLocalMediaItem(any()) } answers { localItem(firstArg()) }
    }

    private val context: Context = mockk {
        val localeList: LocaleList = mockk { every { get(0) } returns Locale.US }
        val configuration: Configuration = mockk { every { locales } returns localeList }
        val res: Resources = mockk { every { this@mockk.configuration } returns configuration }
        every { resources } returns res
    }

    private fun localItem(id: Long): LocalMediaItem = mockk {
        every { displayName } returns "$id.jpg"
        every { contentUri } returns "content://$id"
    }

    private fun processing(id: Long, error: String? = null) =
        ProcessingItem(id, "$id.jpg", "content://$id", error = error, md5 = Md5Hash("$id"))

    private fun shared(id: Long, status: SharedUploadStatus, error: String? = null) = SharedUploadItem(
        id = id,
        displayName = "shared_$id.jpg",
        filePath = "/nonexistent/$id.jpg",
        mimeType = "image/jpeg",
        size = 100L,
        md5 = "0123456789abcdef0123456789abcdef",
        status = status,
        error = error,
    )

    private fun uploads(
        uploading: Set<Long>,
        vararg processing: ProcessingItem,
        shared: List<SharedUploadItem> = emptyList(),
        currentUpload: CurrentUpload? = null,
    ) = UploadsUseCase(
        localMediaUseCase = localMediaUseCase,
        uploadUseCase = mockk<UploadUseCase> {
            every { observeUploading() } returns flowOf(uploading)
            every { observeCurrentUpload() } returns flowOf(currentUpload)
        },
        sharedUploadUseCase = mockk<SharedUploadUseCase> {
            every { observeSharedUploads() } returns flowOf(shared)
        },
        processingUseCase = mockk<ProcessingUseCase> {
            every { observeProcessingMedia() } returns flowOf(Processing(processing.toList()))
        },
        context = context,
    ).observeUploadsInFlight()

    @Test
    fun `sorts a large batch with multiple processing items`() = runTest {
        val jobs = uploads(emptySet(), processing = (1L..32L).map(::processing).toTypedArray())
            .first().jobs

        assertEquals((1L..32L).toList(), jobs.map { it.localItemId })
        assertEquals(List(32) { ProcessingStatus }, jobs.map { it.status })
    }

    @Test
    fun `lists an item uploaded again after it failed processing once as queued`() = runTest {
        val jobs = uploads(setOf(1, 2), processing(1, error = "boom"), processing(3)).first().jobs

        assertEquals(listOf(3L to ProcessingStatus, 1L to InQueue, 2L to InQueue), jobs.map { it.localItemId to it.status })
    }

    @Test
    fun `includes shared uploads with live progress, processing, and failure states`() = runTest {
        val sharedItems = listOf(
            shared(-10L, SharedUploadStatus.QUEUED),
            shared(-11L, SharedUploadStatus.QUEUED),
            shared(-12L, SharedUploadStatus.PROCESSING),
            shared(-13L, SharedUploadStatus.FAILED, error = "timeout"),
        )
        val current = CurrentUpload(UploadItem(-10L, "file:///tmp/10.jpg"), 0.5f)

        val jobs = uploads(emptySet(), shared = sharedItems, currentUpload = current).first().jobs

        assertEquals(
            listOf(
                -12L to ProcessingStatus,
                -10L to Uploading(0.5f, "50.00%"),
                -11L to InQueue,
                -13L to Failed("timeout"),
            ),
            jobs.map { it.localItemId to it.status },
        )
    }
}
