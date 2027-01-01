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

import android.app.DownloadManager
import android.database.Cursor
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.AuthStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationHeadersUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.download.DownloadingMediaItemsQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaOperationResultModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.DownloadId
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.DownloadingRepository
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.MediaId
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowDownloadManager

@RunWith(RobolectricTestRunner::class)
class DownloadUseCaseTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply { Database.Schema.create(this) }
    private val repository = DownloadingRepository(DownloadingMediaItemsQueries(driver))
    private val downloadManager = mockk<DownloadManager>()
    private val mediaUseCase = mockk<MediaUseCase>()
    private val remoteMediaUseCase = mockk<RemoteMediaUseCase>()
    private val authenticationUseCase = mockk<AuthenticationUseCase> {
        coEvery { authenticationStatus() } returns AuthStatusModel.AuthenticatedModel
    }
    private val authenticationHeadersUseCase = mockk<AuthenticationHeadersUseCase>()
    private val serverUseCase = mockk<ServerUseCase>()
    private val underTest = DownloadUseCase(
        downloadManager,
        repository,
        mediaUseCase,
        remoteMediaUseCase,
        authenticationUseCase,
        authenticationHeadersUseCase,
        serverUseCase,
    )

    @Test
    fun `keeps downloads when the download manager cannot be queried`() = runBlocking {
        repository.setDownloading(MediaId("photo"), DownloadId(5))
        every { downloadManager.query(any()) } returns null

        underTest.clearFailuresAndStale()

        assertEquals(setOf("photo"), underTest.getDownloading())
    }

    @Test
    fun `clears downloads the download manager no longer runs`() = runBlocking {
        repository.setDownloading(MediaId("running"), DownloadId(5))
        repository.setDownloading(MediaId("failed"), DownloadId(6))
        every { downloadManager.query(any()) } returns cursorOf(5)

        underTest.clearFailuresAndStale()

        assertEquals(setOf("running"), underTest.getDownloading())
    }

    @Test
    fun `keeps downloads that are still being queued`() = runBlocking {
        val queuing = CompletableDeferred<Unit>()
        val details = CompletableDeferred<Result<MediaOperationResultModel, Throwable>>()
        coEvery { mediaUseCase.refreshDetailsNowIfMissing(any()) } coAnswers {
            queuing.complete(Unit)
            details.await()
        }
        every { downloadManager.query(any()) } returns cursorOf()
        val scheduling = launch(Dispatchers.IO) {
            underTest.scheduleMediaDownload(listOf(RemoteIdModel("photo", false, MediaItemHashModel(Md5Hash("hash"), null))))
        }
        withTimeout(5_000) { queuing.await() }

        underTest.clearFailuresAndStale()

        assertEquals(setOf("photo"), underTest.getDownloading())
        details.complete(Err(IllegalStateException("offline")))
        scheduling.join()
    }

    @Test
    fun `downloads Windows backed photo over active HTTP URL into DCIM Restored folder`() = runBlocking {
        val id = RemoteIdModel("abc123", false, MediaItemHashModel(Md5Hash("abc123"), 1))
        val detailsRow = mockk<RemoteMediaItemDetails>(relaxed = true) {
            every { imagePath } returns """D:\PHV_Backup\mukhlasg7\web\hq934an1_page-0001.jpg"""
        }
        val requestSlot = slot<DownloadManager.Request>()
        coEvery { mediaUseCase.refreshDetailsNowIfMissing(id) } returns Ok(MediaOperationResultModel.SKIPPED)
        every { remoteMediaUseCase.observeRemoteMediaItemDetails("abc123") } returns flowOf(detailsRow)
        every { serverUseCase.getActiveServerUrl() } returns "http://192.168.1.50:8000/"
        every { serverUseCase.getServerUrl() } returns "https://librephotos-2917.0x7sec.com"
        every { authenticationHeadersUseCase.headers("http://192.168.1.50:8000/media/photos/abc123") } returns setOf(
            "Authorization" to "Bearer fresh-token",
        )
        every { downloadManager.enqueue(capture(requestSlot)) } returns 42L

        underTest.scheduleMediaDownload(listOf(id))

        assertTrue(requestSlot.isCaptured)
        val shadow = Shadow.extract<ShadowDownloadManager.ShadowRequest>(requestSlot.captured)
        assertEquals("http://192.168.1.50:8000/media/photos/abc123", shadow.uri.toString())
        assertEquals("hq934an1_page-0001.jpg", shadow.title.toString())
        assertEquals("image/jpeg", shadow.mimeType)
        val destinationPath = shadow.destination.path.orEmpty().replace('\\', '/')
        assertTrue(
            "Expected DCIM/Restored destination but was $destinationPath",
            destinationPath.endsWith("/DCIM/Restored/hq934an1_page-0001.jpg"),
        )
        assertEquals(setOf("abc123"), underTest.getDownloading())
        coVerify(exactly = 1) { authenticationUseCase.authenticationStatus() }
    }

    @Test
    fun `falls back to public HTTPS server URL and handles videos cleanly`() = runBlocking {
        val id = RemoteIdModel("vid99", true, MediaItemHashModel(Md5Hash("vid99"), 1))
        val detailsRow = mockk<RemoteMediaItemDetails>(relaxed = true) {
            every { imagePath } returns "/data/photos/2026/clip.MOV"
        }
        val requestSlot = slot<DownloadManager.Request>()
        coEvery { mediaUseCase.refreshDetailsNowIfMissing(id) } returns Ok(MediaOperationResultModel.SKIPPED)
        every { remoteMediaUseCase.observeRemoteMediaItemDetails("vid99") } returns flowOf(detailsRow)
        every { serverUseCase.getActiveServerUrl() } returns null
        every { serverUseCase.getServerUrl() } returns "https://librephotos-2917.0x7sec.com/"
        every { authenticationHeadersUseCase.headers("https://librephotos-2917.0x7sec.com/media/photos/vid99.mp4") } returns setOf(
            "Authorization" to "Bearer token-2",
        )
        every { downloadManager.enqueue(capture(requestSlot)) } returns 77L

        underTest.scheduleMediaDownload(listOf(id))

        val shadow = Shadow.extract<ShadowDownloadManager.ShadowRequest>(requestSlot.captured)
        assertEquals("https://librephotos-2917.0x7sec.com/media/photos/vid99.mp4", shadow.uri.toString())
        assertEquals("clip.mov", shadow.title.toString())
        assertEquals("video/quicktime", shadow.mimeType)
        val destinationPath = shadow.destination.path.orEmpty().replace('\\', '/')
        assertTrue(destinationPath.endsWith("/DCIM/Restored/clip.mov"))
    }

    @Test
    fun `clears downloading state when server URL is not HTTP or HTTPS`() = runBlocking {
        val id = RemoteIdModel("bad1", false, MediaItemHashModel(Md5Hash("bad1"), 1))
        coEvery { mediaUseCase.refreshDetailsNowIfMissing(id) } returns Ok(MediaOperationResultModel.SKIPPED)
        every { serverUseCase.getActiveServerUrl() } returns """D:\PHV_Backup\mukhlasg7"""
        every { serverUseCase.getServerUrl() } returns """D:\PHV_Backup\mukhlasg7"""

        underTest.scheduleMediaDownload(listOf(id))

        assertEquals(emptySet<String>(), underTest.getDownloading())
        verify(exactly = 0) { downloadManager.enqueue(any()) }
    }

    private fun cursorOf(vararg ids: Long): Cursor {
        val rows = ids.iterator()
        var current = 0L
        return mockk(relaxed = true) {
            every { moveToNext() } answers { rows.hasNext().also { if (it) current = rows.next() } }
            every { getColumnIndex(DownloadManager.COLUMN_ID) } returns 0
            every { getLong(0) } answers { current }
        }
    }
}
