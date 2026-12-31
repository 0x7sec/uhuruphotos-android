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
package com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.work

import android.app.Application
import android.app.Notification
import android.content.BroadcastReceiver
import androidx.work.ListenableWorker.Result
import androidx.work.ProgressUpdater
import androidx.work.WorkerParameters
import androidx.work.impl.utils.futures.SettableFuture
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome.ALREADY_EXISTS
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome.UPLOADED
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadStatus
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.notification.api.ForegroundInfoBuilder
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SharedUploadsWorkerTest {

    private val sharedUploadUseCase: SharedUploadUseCase = mockk(relaxed = true)
    private val uploadUseCase: UploadUseCase = mockk(relaxed = true)
    private val foregroundInfoBuilder: ForegroundInfoBuilder = mockk(relaxed = true) {
        coEvery {
            buildNotification<BroadcastReceiver>(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Notification()
    }

    @Before
    fun setUp() {
        mockkStatic(STRING_RESOURCES, PLURAL_RESOURCES)
        coEvery { getString(any()) } returns "text"
        coEvery { getString(any(), *anyVararg()) } returns "1 of 2"
        coEvery { getPluralString(any(), any(), *anyVararg()) } returns "1 item"
    }

    @After
    fun tearDown() {
        unmockkStatic(STRING_RESOURCES, PLURAL_RESOURCES)
    }

    private fun worker(runAttemptCount: Int = 0): SharedUploadsWorker {
        val params: WorkerParameters = mockk(relaxed = true) {
            every { id } returns UUID.randomUUID()
            every { this@mockk.runAttemptCount } returns runAttemptCount
            every { taskExecutor } returns mockk(relaxed = true)
            every { progressUpdater } returns ProgressUpdater { _, _, _ ->
                SettableFuture.create<Void>().apply { set(null) }
            }
        }
        return SharedUploadsWorker(
            context = RuntimeEnvironment.getApplication(),
            params = params,
            sharedUploadUseCase = sharedUploadUseCase,
            uploadUseCase = uploadUseCase,
            foregroundInfoBuilder = foregroundInfoBuilder,
        )
    }

    private fun item(id: Long) = SharedUploadItem(
        id = id,
        displayName = "item_$id.jpg",
        filePath = "/tmp/item_$id.jpg",
        mimeType = "image/jpeg",
        size = 100L,
        md5 = "0123456789abcdef0123456789abcdef",
        status = SharedUploadStatus.QUEUED,
        error = null,
    )

    @Test
    fun `drains pending shared uploads including items queued mid-run and posts completion notification`() = runTest {
        coEvery { sharedUploadUseCase.getPendingSharedUploads() } returnsMany listOf(
            listOf(item(-1L)),
            listOf(item(-1L), item(-2L)),
            emptyList(),
        )
        coEvery { sharedUploadUseCase.uploadSharedItem(-1L, any()) } returns Ok(UPLOADED)
        coEvery { sharedUploadUseCase.uploadSharedItem(-2L, any()) } returns Ok(ALREADY_EXISTS)

        val underTest = worker()
        val result = underTest.work()

        assertEquals(Result.success(), result)
        assertNotNull(underTest.getFinishedNotification(result))
        verify { sharedUploadUseCase.cleanupOrphanedFiles() }
        verify { uploadUseCase.setCurrentUpload(null) }
    }

    @Test
    fun `posts already backed up notification when all shared items already exist on server`() = runTest {
        coEvery { sharedUploadUseCase.getPendingSharedUploads() } returnsMany listOf(
            listOf(item(-5L)),
            emptyList(),
        )
        coEvery { sharedUploadUseCase.uploadSharedItem(-5L, any()) } returns Ok(ALREADY_EXISTS)

        val underTest = worker()
        val result = underTest.work()

        assertEquals(Result.success(), result)
        assertNotNull(underTest.getFinishedNotification(result))
    }

    @Test
    fun `retries failed shared uploads before max attempts and marks failed after`() = runTest {
        val error = IOException("network down")
        coEvery { sharedUploadUseCase.getPendingSharedUploads() } returns listOf(item(-3L))
        coEvery { sharedUploadUseCase.uploadSharedItem(-3L, any()) } returns Err(error)

        val retrying = worker(runAttemptCount = 1)
        val retryResult = retrying.work()
        assertEquals(Result.retry(), retryResult)
        assertNull(retrying.getFinishedNotification(retryResult))
        verify(exactly = 0) { sharedUploadUseCase.markSharedUploadFailed(-3L, any()) }

        val failing = worker(runAttemptCount = 4)
        val failResult = failing.work()
        assertEquals(Result.failure(), failResult)
        assertNotNull(failing.getFinishedNotification(failResult))
        verify(exactly = 1) { sharedUploadUseCase.markSharedUploadFailed(-3L, error) }
    }

    private companion object {
        const val STRING_RESOURCES = "org.jetbrains.compose.resources.StringResourcesKt"
        const val PLURAL_RESOURCES = "org.jetbrains.compose.resources.PluralStringResourcesKt"
    }
}
