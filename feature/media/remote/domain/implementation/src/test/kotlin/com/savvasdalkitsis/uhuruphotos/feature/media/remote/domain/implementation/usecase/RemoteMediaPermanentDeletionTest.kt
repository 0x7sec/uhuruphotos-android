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
package com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.usecase

import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.repository.RemoteMediaCollectionsRepository
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.repository.RemoteMediaRepository
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.service.http.RemoteMediaService
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.service.http.request.RemoteMediaItemDeleteRequestData
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.service.http.response.RemoteMediaEmptyTrashResponseData
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.service.http.response.RemoteMediaHashOperationResponseData
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.worker.RemoteMediaItemWorkScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class RemoteMediaPermanentDeletionTest {

    private val repository: RemoteMediaRepository = mockk(relaxed = true) {
        coEvery { contentHashOf("photo-1") } returns "hash-1"
        coEvery { contentHashOf("photo-2") } returns "hash-2"
    }
    private val service: RemoteMediaService = mockk()
    private val underTest = RemoteMediaUseCase(
        repository,
        mockk<RemoteMediaCollectionsRepository>(relaxed = true),
        service,
        mockk<RemoteMediaItemWorkScheduler>(relaxed = true),
        mockk(),
        mockk(),
        mockk(relaxed = true),
    )

    private fun deleteResponse(status: Boolean, code: Int = 200) = Response.success(
        RemoteMediaHashOperationResponseData(status = status),
    )

    private fun errorResponse() = Response.error<RemoteMediaHashOperationResponseData>(
        500,
        "".toResponseBody(),
    )

    @Test
    fun `deletes the hashes of the selected photos and removes them locally on success`() = runTest {
        coEvery { service.deleteMediaItemPermanently(any()) } returns deleteResponse(status = true)

        assertTrue(underTest.deleteMediaItemsNow(setOf("photo-1", "photo-2")))

        coVerify {
            service.deleteMediaItemPermanently(
                RemoteMediaItemDeleteRequestData(mediaHashes = listOf("hash-1", "hash-2")),
            )
        }
        verify { repository.deleteMediaItem("photo-1") }
        verify { repository.deleteMediaItem("photo-2") }
    }

    @Test
    fun `does not remove photos locally when the server reports failure`() = runTest {
        coEvery { service.deleteMediaItemPermanently(any()) } returns deleteResponse(status = false)

        assertFalse(underTest.deleteMediaItemsNow(setOf("photo-1")))
        verify(exactly = 0) { repository.deleteMediaItem(any()) }
    }

    @Test
    fun `does not remove photos locally when the delete request fails`() = runTest {
        coEvery { service.deleteMediaItemPermanently(any()) } returns errorResponse()

        assertFalse(underTest.deleteMediaItemsNow(setOf("photo-1")))
        verify(exactly = 0) { repository.deleteMediaItem(any()) }
    }

    @Test
    fun `empties the trash on the server and clears the local trash on success`() = runTest {
        coEvery { service.emptyTrash() } returns Response.success(RemoteMediaEmptyTrashResponseData(status = true))

        assertTrue(underTest.emptyTrashNow())

        verify { repository.clearTrash() }
    }

    @Test
    fun `keeps the local trash when the server reports the empty trash job did not start`() = runTest {
        coEvery { service.emptyTrash() } returns Response.success(RemoteMediaEmptyTrashResponseData(status = false))

        assertFalse(underTest.emptyTrashNow())

        verify(exactly = 0) { repository.clearTrash() }
    }

    @Test
    fun `keeps the local trash when emptying the trash fails`() = runTest {
        coEvery { service.emptyTrash() } returns Response.error(500, "".toResponseBody())

        assertFalse(underTest.emptyTrashNow())

        verify(exactly = 0) { repository.clearTrash() }
    }

    @Test
    fun `treats an already empty trash on the server as success`() = runTest {
        coEvery { service.emptyTrash() } returns Response.error(404, "".toResponseBody())

        assertTrue(underTest.emptyTrashNow())

        verify { repository.clearTrash() }
    }
}
