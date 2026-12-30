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
package com.savvasdalkitsis.uhuruphotos.feature.local.domain.implementation.usecase

import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.ServerTokenModel
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.entities.media.DbRemoteMediaItemSummary
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaFolderOnDeviceModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemInstanceModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemSyncStateModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalMediaFolder
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalPermissions
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadJob
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadStatus
import com.savvasdalkitsis.uhuruphotos.feature.uploads.domain.api.model.Uploads
import com.savvasdalkitsis.uhuruphotos.feature.uploads.domain.api.usecase.UploadsUseCase
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.model.WelcomeStatus
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.WelcomeUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAlbumUseCaseTest {

    private val md5Synced = "0123456789abcdef0123456789abcdef"
    private val md5Local = "fedcba9876543210fedcba9876543210"
    private val folder = LocalMediaFolder(7, "Camera")

    private val localFolderFlow = MutableStateFlow<MediaFolderOnDeviceModel>(
        MediaFolderOnDeviceModel.FoundModel(folder to emptyList())
    )
    private val remoteSummariesFlow = MutableStateFlow<List<DbRemoteMediaItemSummary>>(emptyList())
    private val uploadsFlow = MutableStateFlow(Uploads(emptyList()))
    private val welcomeStatusFlow = MutableStateFlow(
        WelcomeStatus(LocalPermissions.Granted, ServerTokenModel.ValidModel("token"))
    )

    private val mediaUseCase: MediaUseCase = mockk {
        every { observeLocalAlbum(7) } returns localFolderFlow
        coEvery { any<List<DbRemoteMediaItemSummary>>().mapToMediaItems() } answers {
            val summaries = firstArg<List<DbRemoteMediaItemSummary>>()
            Ok(summaries.map { summary ->
                val hash = MediaItemHashModel.fromRemoteMediaHash(summary.url, 4)
                MediaItemInstanceModel(
                    id = RemoteIdModel(summary.id, summary.type == "video", hash),
                    mediaHash = hash,
                    displayDayDate = summary.date.orEmpty(),
                    sortableDate = summary.date,
                    isFavourite = (summary.rating ?: 0) >= 4,
                )
            })
        }
    }
    private val remoteMediaUseCase: RemoteMediaUseCase = mockk {
        every { observeAllRemoteMediaSummaries() } returns remoteSummariesFlow
    }
    private val uploadsUseCase: UploadsUseCase = mockk {
        every { observeUploadsInFlight() } returns uploadsFlow
    }
    private val welcomeUseCase: WelcomeUseCase = mockk {
        every { observeWelcomeStatus() } returns welcomeStatusFlow
    }

    private val underTest = LocalAlbumUseCase(
        mediaUseCase = mediaUseCase,
        localMediaUseCase = mockk(relaxed = true),
        remoteMediaUseCase = remoteMediaUseCase,
        uploadsUseCase = uploadsUseCase,
        welcomeUseCase = welcomeUseCase,
        preferences = mockk(relaxed = true),
    )

    private fun localItem(
        id: Long,
        md5: String,
        userId: Int? = 4,
        day: String = "29 Dec 2026",
        sortable: String = "2026-12-29T10:00:00",
        isVideo: Boolean = false,
    ): MediaItemModel {
        val hash = MediaItemHashModel(Md5Hash(md5), userId)
        return MediaItemInstanceModel(
            id = LocalIdModel(id, 7, isVideo, "content://media/$id", "file:///thumb/$id", hash),
            mediaHash = hash,
            displayDayDate = day,
            sortableDate = sortable,
        )
    }

    private fun remoteSummary(
        id: String,
        contentHash: String,
        date: String? = "29 Dec 2026",
        rating: Int = 0,
        type: String = "image",
    ) = DbRemoteMediaItemSummary(
        id = id,
        dominantColor = null,
        url = contentHash,
        location = null,
        date = date,
        birthTime = null,
        aspectRatio = 1f,
        type = type,
        videoLength = null,
        rating = rating,
        gpsLat = null,
        gpsLon = null,
        containerId = "day-1",
    )

    @Test
    fun `marks backed up local items as synced with their remote id`() = runTest {
        localFolderFlow.value = MediaFolderOnDeviceModel.FoundModel(
            folder to listOf(localItem(1, md5Synced), localItem(2, md5Local))
        )
        remoteSummariesFlow.value = listOf(
            remoteSummary("remote-uuid", "${md5Synced}4", rating = 5),
        )

        val (_, collections) = underTest.observeLocalAlbum(7).first()
        val items = collections.flatMap { it.mediaItems }
        val synced = items.single { it.mediaHash.md5.value == md5Synced }
        val localOnly = items.single { it.mediaHash.md5.value == md5Local }

        assertEquals(MediaItemSyncStateModel.SYNCED, synced.id.syncState)
        assertEquals("remote-uuid", synced.id.findRemote?.value)
        assertEquals(setOf(1L), synced.id.findLocals.map { it.value }.toSet())
        assertTrue(synced.isFavourite)

        assertEquals(MediaItemSyncStateModel.LOCAL_ONLY, localOnly.id.syncState)
        assertNull(localOnly.id.findRemote)
    }

    @Test
    fun `reflects uploading and processing states for local items in flight`() = runTest {
        localFolderFlow.value = MediaFolderOnDeviceModel.FoundModel(
            folder to listOf(
                localItem(1, md5Synced),
                localItem(2, md5Local),
                localItem(3, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"),
            )
        )
        uploadsFlow.value = Uploads(
            jobs = listOf(
                UploadJob(1, null, "content://media/1", UploadStatus.Uploading(0.5f, "50%")),
                UploadJob(2, null, "content://media/2", UploadStatus.Processing),
                UploadJob(3, null, "content://media/3", UploadStatus.Failed("error")),
            )
        )

        val items = underTest.observeLocalAlbum(7).first().second.flatMap { it.mediaItems }

        assertEquals(MediaItemSyncStateModel.UPLOADING, items.single { it.id.findLocals.single().value == 1L }.id.syncState)
        assertEquals(MediaItemSyncStateModel.PROCESSING, items.single { it.id.findLocals.single().value == 2L }.id.syncState)
        assertEquals(MediaItemSyncStateModel.LOCAL_ONLY, items.single { it.id.findLocals.single().value == 3L }.id.syncState)
    }

    @Test
    fun `keeps local day grouping when matching remote summary is undated`() = runTest {
        localFolderFlow.value = MediaFolderOnDeviceModel.FoundModel(
            folder to listOf(localItem(1, md5Synced, day = "29 Dec 2026"))
        )
        remoteSummariesFlow.value = listOf(
            remoteSummary("remote-uuid", "${md5Synced}4", date = null),
        )

        val collections = underTest.observeLocalAlbum(7).first().second

        assertEquals("29 Dec 2026", collections.single().displayTitle)
        assertEquals(MediaItemSyncStateModel.SYNCED, collections.single().mediaItems.single().id.syncState)
    }

    @Test
    fun `does not match remote summaries owned by a different user or when logged out`() = runTest {
        localFolderFlow.value = MediaFolderOnDeviceModel.FoundModel(
            folder to listOf(localItem(1, md5Synced, userId = 4))
        )
        remoteSummariesFlow.value = listOf(
            remoteSummary("other-user-uuid", "${md5Synced}9"),
        )

        val item = underTest.observeLocalAlbum(7).first().second.flatMap { it.mediaItems }.single()
        assertEquals(MediaItemSyncStateModel.LOCAL_ONLY, item.id.syncState)

        welcomeStatusFlow.value = WelcomeStatus(LocalPermissions.Granted, ServerTokenModel.NotFoundModel)
        remoteSummariesFlow.value = listOf(remoteSummary("remote-uuid", "${md5Synced}4"))

        val loggedOutItem = underTest.observeLocalAlbum(7).first().second.flatMap { it.mediaItems }.single()
        assertEquals(MediaItemSyncStateModel.LOCAL_ONLY, loggedOutItem.id.syncState)
    }
}
