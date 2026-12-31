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

import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload.SharedUploadItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.User
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedMediaInput
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadEnqueueResult
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome.ALREADY_EXISTS
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome.UPLOADED
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadStatus
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.work.UploadWorkScheduler
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.usecase.UserUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.repository.SharedUploadRepository
import com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.service.http.UploadService
import com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.service.http.response.UploadCompleteResponseData
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class SharedUploadUseCaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository: SharedUploadRepository = mockk(relaxed = true)
    private val stager: SharedMediaStager = mockk()
    private val userUseCase: UserUseCase = mockk()
    private val remoteMediaUseCase: RemoteMediaUseCase = mockk()
    private val chunkedUploader: ChunkedUploader = mockk()
    private val uploadService: UploadService = mockk()
    private val scheduler: UploadWorkScheduler = mockk(relaxed = true)
    private val user: User = mockk { every { id } returns 4 }

    private val underTest = SharedUploadUseCase(
        sharedUploadRepository = repository,
        sharedMediaStager = stager,
        userUseCase = userUseCase,
        remoteMediaUseCase = remoteMediaUseCase,
        chunkedUploader = chunkedUploader,
        uploadService = uploadService,
        uploadWorkScheduler = scheduler,
    )

    @Test
    fun `stages valid shared items, tracks partial failures, and schedules worker`() = runTest {
        val dir = tempFolder.newFolder("stage")
        val first = SharedMediaInput("content://1", "a.jpg", "image/jpeg", 10L)
        val second = SharedMediaInput("content://2", "b.mp4", "video/mp4", 20L)
        every { repository.stagingDir() } returns dir
        every { repository.nextId() } returnsMany listOf(-10L, -11L)
        every { stager.stage(first, dir, -10L) } returns SharedMediaStager.StagedMedia(
            displayName = "a.jpg",
            filePath = "${dir.absolutePath}/10_a.jpg",
            size = 10L,
            md5 = "0123456789abcdef0123456789abcdef",
        )
        every { stager.stage(second, dir, -11L) } throws IOException("unreadable")
        val progressSteps = mutableListOf<Pair<Int, Int>>()

        val result = underTest.stageAndEnqueue(listOf(first, second)) { c, t -> progressSteps += c to t }

        assertEquals(SharedUploadEnqueueResult(queuedCount = 1, failedCount = 1), result)
        assertEquals(listOf(1 to 2, 2 to 2), progressSteps)
        verify(exactly = 1) { repository.insert(match { it.id == -10L && it.displayName == "a.jpg" }) }
        verify(exactly = 1) { scheduler.scheduleSharedUploads() }
    }

    @Test
    fun `does not schedule worker when no shared item could be staged`() = runTest {
        val dir = tempFolder.newFolder("stage_fail")
        val input = SharedMediaInput("content://1", "a.jpg", "image/jpeg", 10L)
        every { repository.stagingDir() } returns dir
        every { repository.nextId() } returns -1L
        every { stager.stage(input, dir, -1L) } throws IOException("denied")

        val result = underTest.stageAndEnqueue(listOf(input))

        assertEquals(SharedUploadEnqueueResult(queuedCount = 0, failedCount = 1), result)
        verify(exactly = 0) { scheduler.scheduleSharedUploads() }
    }

    @Test
    fun `skips chunk upload and deletes staged file when server already has md5`() = runTest {
        val file = tempFolder.newFile("dup.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val row = stagedRow(-5L, file.absolutePath)
        coEvery { repository.get(-5L) } returns row
        coEvery { userUseCase.getRemoteUserOrRefresh() } returns Ok(user)
        coEvery { remoteMediaUseCase.exists(MediaItemHashModel(Md5Hash(row.md5), 4)) } returns Ok(true)

        val result = underTest.uploadSharedItem(-5L) { _, _ -> }

        assertEquals(Ok(ALREADY_EXISTS), result)
        verify { repository.delete(-5L) }
        coVerify(exactly = 0) { uploadService.completeUpload(any(), any(), any(), any()) }
    }

    @Test
    fun `uploads chunks, completes upload, deletes staged file, and schedules post processing`() = runTest {
        val file = tempFolder.newFile("clip.mp4").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val row = stagedRow(-9L, file.absolutePath, displayName = "clip.mp4", mimeType = "video/mp4")
        coEvery { repository.get(-9L) } returns row
        coEvery { userUseCase.getRemoteUserOrRefresh() } returns Ok(user)
        coEvery { remoteMediaUseCase.exists(MediaItemHashModel(Md5Hash(row.md5), 4)) } returns Ok(false)
        coEvery {
            chunkedUploader.uploadFileInChunks(file, 4L, user, 0L, any(), any(), any())
        } coAnswers {
            arg<(Long, String) -> Unit>(5).invoke(4L, "up-9")
            Ok(Unit)
        }
        coEvery { uploadService.completeUpload(any(), any(), any(), any()) } returns
            UploadCompleteResponseData(jobId = "j1", photoId = "photo-9")

        val result = underTest.uploadSharedItem(-9L) { _, _ -> }

        assertEquals(Ok(UPLOADED), result)
        verify { repository.updateOffset(-9L, 4L) }
        verify { repository.updateUploadId(-9L, "up-9") }
        verify { repository.setCompleted(-9L) }
        verify { repository.deleteStagedFile(file.absolutePath) }
        verify { repository.setStatus(-9L, SharedUploadStatus.PROCESSING, null) }
        verify {
            scheduler.schedulePostUploadProcessing(
                MediaItemHashModel(Md5Hash(row.md5), 4),
                -9L,
                "photo-9",
            )
        }
    }

    @Test
    fun `fails cleanly when staged file is missing`() = runTest {
        val row = stagedRow(-12L, "${tempFolder.root.absolutePath}/missing.jpg")
        coEvery { repository.get(-12L) } returns row
        coEvery { userUseCase.getRemoteUserOrRefresh() } returns Ok(user)
        coEvery { remoteMediaUseCase.exists(MediaItemHashModel(Md5Hash(row.md5), 4)) } returns Ok(false)

        val result = underTest.uploadSharedItem(-12L) { _, _ -> }

        assertTrue(result.isErr)
    }

    private fun stagedRow(
        id: Long,
        filePath: String,
        displayName: String = "photo.jpg",
        mimeType: String = "image/jpeg",
    ) = SharedUploadItems(
        id = id,
        displayName = displayName,
        filePath = filePath,
        mimeType = mimeType,
        size = 4L,
        md5 = "0123456789abcdef0123456789abcdef",
        offset = 0L,
        completed = false,
        uploadId = "",
        status = SharedUploadStatus.QUEUED.name,
        error = null,
    )
}
