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
import app.cash.sqldelight.adapter.primitive.IntColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.AuthStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.lightbox.LightboxDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.lightbox.LightboxDetailsQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.download.DownloadingMediaItemsQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaOperationResultModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.DownloadId
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.DownloadingRepository
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.MediaId
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class DownloadUseCaseTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply { Database.Schema.create(this) }
    private val repository = DownloadingRepository(DownloadingMediaItemsQueries(driver))
    private val lightboxDetailsQueries = LightboxDetailsQueries(
        driver,
        LightboxDetails.Adapter(IntColumnAdapter, IntColumnAdapter),
    )
    private val downloadManager = mockk<DownloadManager>()
    private val mediaUseCase = mockk<MediaUseCase>()
    private val localMediaUseCase = mockk<LocalMediaUseCase>(relaxed = true) {
        coEvery { refreshLocalMediaItem(any(), any()) } returns Ok(Unit)
    }
    private val remoteMediaUseCase = mockk<RemoteMediaUseCase>()
    private val authenticationUseCase = mockk<AuthenticationUseCase> {
        coEvery { authenticationStatus() } returns AuthStatusModel.AuthenticatedModel
    }
    private val serverUseCase = mockk<ServerUseCase>(relaxed = true)

    private var requestedUrls = mutableListOf<String>()
    private var httpHandler: (String) -> Response = { url ->
        okResponse(url, byteArrayOf(1, 2, 3, 4))
    }
    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val url = chain.request().url.toString()
            requestedUrls += url
            httpHandler(url)
        }
        .build()

    private var lastSavedDestination: DownloadDestination? = null
    private var lastSavedBytes: ByteArray? = null
    private var nextSavedResult = SavedRestoredMedia(
        mediaStoreId = 901L,
        localPath = "/storage/emulated/0/DCIM/Restored/hq934an1_page-0001.jpg",
    )
    private val mediaWriter = RestoredMediaWriter { stream, destination, _ ->
        lastSavedDestination = destination
        lastSavedBytes = stream.readBytes()
        nextSavedResult
    }

    private val underTest = DownloadUseCase(
        downloadManager = downloadManager,
        downloadingRepository = repository,
        mediaUseCase = mediaUseCase,
        localMediaUseCase = localMediaUseCase,
        remoteMediaUseCase = remoteMediaUseCase,
        lightboxDetailsQueries = lightboxDetailsQueries,
        authenticationUseCase = authenticationUseCase,
        serverUseCase = serverUseCase,
        okHttpClient = okHttpClient,
        mediaWriter = mediaWriter,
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
    fun `downloads photo into DCIM Restored, updates local path, indexes media, and clears downloading`() = runBlocking {
        val id = RemoteIdModel("abc123", false, MediaItemHashModel(Md5Hash("abc123"), 1))
        val detailsRow = mockk<RemoteMediaItemDetails>(relaxed = true) {
            every { imagePath } returns """D:\PHV_Backup\mukhlasg7\web\hq934an1_page-0001.jpg"""
        }
        coEvery { mediaUseCase.refreshDetailsNowIfMissing(id) } returns Ok(MediaOperationResultModel.SKIPPED)
        every { remoteMediaUseCase.observeRemoteMediaItemDetails("abc123") } returns flowOf(detailsRow)
        every { serverUseCase.getActiveServerUrl() } returns "http://192.168.100.232:8000/"
        every { serverUseCase.getServerUrl() } returns "https://librephotos-2917.0x7sec.com"
        every { serverUseCase.getPublicServerUrl() } returns "https://librephotos-2917.0x7sec.com"

        underTest.scheduleMediaDownload(listOf(id))

        assertEquals(listOf("http://192.168.100.232:8000/media/photos/abc123"), requestedUrls)
        assertEquals(
            DownloadDestination(
                title = "hq934an1_page-0001.jpg",
                subPath = "Restored/hq934an1_page-0001.jpg",
                mimeType = "image/jpeg",
            ),
            lastSavedDestination,
        )
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), lastSavedBytes)
        assertEquals(
            "/storage/emulated/0/DCIM/Restored/hq934an1_page-0001.jpg",
            lightboxDetailsQueries.get("abc123").executeAsOneOrNull()?.localPaths,
        )
        assertEquals(emptySet<String>(), underTest.getDownloading())
        coVerify(exactly = 1) { authenticationUseCase.authenticationStatus() }
        coVerify(exactly = 1) { localMediaUseCase.refreshLocalMediaItem(901L, false) }
    }

    @Test
    fun `falls back to public HTTPS server when local server times out`() = runBlocking {
        val id = RemoteIdModel("vid99", true, MediaItemHashModel(Md5Hash("vid99"), 1))
        val detailsRow = mockk<RemoteMediaItemDetails>(relaxed = true) {
            every { imagePath } returns "/data/photos/2026/clip.MOV"
        }
        nextSavedResult = SavedRestoredMedia(
            mediaStoreId = 902L,
            localPath = "/storage/emulated/0/DCIM/Restored/clip.mov",
        )
        coEvery { mediaUseCase.refreshDetailsNowIfMissing(id) } returns Ok(MediaOperationResultModel.SKIPPED)
        every { remoteMediaUseCase.observeRemoteMediaItemDetails("vid99") } returns flowOf(detailsRow)
        every { serverUseCase.getActiveServerUrl() } returns "http://192.168.100.232:8000"
        every { serverUseCase.getServerUrl() } returns "http://192.168.100.232:8000"
        every { serverUseCase.getPublicServerUrl() } returns "https://librephotos-2917.0x7sec.com"
        httpHandler = { url ->
            if (url.startsWith("http://192.168.100.232")) {
                throw IOException("failed to connect after 20000ms")
            }
            okResponse(url, byteArrayOf(9, 8, 7))
        }

        underTest.scheduleMediaDownload(listOf(id))

        assertEquals(
            listOf(
                "http://192.168.100.232:8000/media/photos/vid99.mp4",
                "https://librephotos-2917.0x7sec.com/media/photos/vid99.mp4",
            ),
            requestedUrls,
        )
        assertEquals(
            "/storage/emulated/0/DCIM/Restored/clip.mov",
            lightboxDetailsQueries.get("vid99").executeAsOneOrNull()?.localPaths,
        )
        assertEquals(emptySet<String>(), underTest.getDownloading())
        coVerify(exactly = 1) { localMediaUseCase.refreshLocalMediaItem(902L, true) }
    }

    @Test
    fun `clears downloading state when server URL is invalid or download fails`() = runBlocking {
        val id = RemoteIdModel("bad1", false, MediaItemHashModel(Md5Hash("bad1"), 1))
        coEvery { mediaUseCase.refreshDetailsNowIfMissing(id) } returns Ok(MediaOperationResultModel.SKIPPED)
        every { serverUseCase.getActiveServerUrl() } returns """D:\PHV_Backup\mukhlasg7"""
        every { serverUseCase.getServerUrl() } returns """D:\PHV_Backup\mukhlasg7"""
        every { serverUseCase.getPublicServerUrl() } returns null

        underTest.scheduleMediaDownload(listOf(id))

        assertEquals(emptySet<String>(), underTest.getDownloading())
        assertEquals(emptyList<String>(), requestedUrls)
    }

    private fun okResponse(url: String, bytes: ByteArray): Response = Response.Builder()
        .request(okhttp3.Request.Builder().url(url).build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(bytes.toResponseBody("application/octet-stream".toMediaType()))
        .build()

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
