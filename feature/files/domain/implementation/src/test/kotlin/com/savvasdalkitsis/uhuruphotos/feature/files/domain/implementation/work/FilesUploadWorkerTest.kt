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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.work

import android.app.Application
import android.app.Notification
import android.content.BroadcastReceiver
import androidx.work.ListenableWorker.Result
import androidx.work.ProgressUpdater
import androidx.work.WorkerParameters
import androidx.work.impl.utils.futures.SettableFuture
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.repository.FilesUploadRepository
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.CopypartyApiClient
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response.StagedFileUploadRecord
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class FilesUploadWorkerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository: FilesUploadRepository = mockk(relaxed = true)
    private val apiClient: CopypartyApiClient = mockk(relaxed = true)
    private val foregroundInfoBuilder: ForegroundInfoBuilder = mockk(relaxed = true) {
        coEvery {
            buildNotification<BroadcastReceiver>(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Notification()
    }

    @Before
    fun setUp() {
        mockkStatic(STRING_RESOURCES, PLURAL_RESOURCES)
        coEvery { getString(any()) } returns "text"
        coEvery { getString(any(), *anyVararg()) } returns "1 of 1"
        coEvery { getPluralString(any(), any(), *anyVararg()) } returns "1 file"
    }

    @After
    fun tearDown() {
        unmockkStatic(STRING_RESOURCES, PLURAL_RESOURCES)
    }

    private fun worker(runAttemptCount: Int = 0): FilesUploadWorker {
        val params: WorkerParameters = mockk(relaxed = true) {
            every { id } returns UUID.randomUUID()
            every { this@mockk.runAttemptCount } returns runAttemptCount
            every { taskExecutor } returns mockk(relaxed = true)
            every { progressUpdater } returns ProgressUpdater { _, _, _ ->
                SettableFuture.create<Void>().apply { set(null) }
            }
        }
        return FilesUploadWorker(
            context = RuntimeEnvironment.getApplication(),
            params = params,
            repository = repository,
            apiClient = apiClient,
            foregroundInfoBuilder = foregroundInfoBuilder,
        )
    }

    private fun record(id: String, path: String) = StagedFileUploadRecord(
        id = id,
        userRoot = "/files/u/mukhlasg7",
        targetRelativePath = "Docs",
        fileName = "report.pdf",
        filePath = path,
        sizeBytes = 10L,
        lastModifiedSeconds = 1700000000L,
    )

    @Test
    fun `uploads staged files and posts completion notification`() = runTest {
        val file = tempFolder.newFile("a.bin").apply { writeText("0123456789") }
        val rec = record("r1", file.absolutePath)
        every { repository.getPendingRecords() } returnsMany listOf(listOf(rec), emptyList())
        coEvery { apiClient.uploadFile(any(), any(), any(), any(), any(), any()) } coAnswers {
            arg<suspend (Long, Long) -> Unit>(5).invoke(10L, 10L)
        }

        val underTest = worker()
        val result = underTest.work()

        assertEquals(Result.success(), result)
        assertNotNull(underTest.getFinishedNotification(result))
        verify { repository.markCompleted("r1") }
    }

    @Test
    fun `retries on transient failure and marks failed after max attempts`() = runTest {
        val file = tempFolder.newFile("b.bin").apply { writeText("0123456789") }
        val rec = record("r2", file.absolutePath)
        every { repository.getPendingRecords() } returns listOf(rec)
        coEvery { apiClient.uploadFile(any(), any(), any(), any(), any(), any()) } throws IOException("offline")

        val retrying = worker(runAttemptCount = 1)
        val retryResult = retrying.work()
        assertEquals(Result.retry(), retryResult)
        assertNull(retrying.getFinishedNotification(retryResult))
        verify(exactly = 0) { repository.markFailed("r2") }

        val failing = worker(runAttemptCount = 4)
        val failResult = failing.work()
        assertEquals(Result.failure(), failResult)
        assertNotNull(failing.getFinishedNotification(failResult))
        verify(exactly = 1) { repository.markFailed("r2") }
    }

    private companion object {
        const val STRING_RESOURCES = "org.jetbrains.compose.resources.StringResourcesKt"
        const val PLURAL_RESOURCES = "org.jetbrains.compose.resources.PluralStringResourcesKt"
    }
}
