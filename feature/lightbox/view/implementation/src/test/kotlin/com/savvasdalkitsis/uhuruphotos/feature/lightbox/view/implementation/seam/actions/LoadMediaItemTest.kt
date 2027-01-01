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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions

import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.api.model.FeedFetchTypeModel
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.api.usecase.FeedUseCase
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.domain.api.model.LightboxDetailsModel
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.domain.api.usecase.LightboxUseCase
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.api.model.LightboxSequenceDataSourceModel
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.api.model.LightboxSequenceDataSourceModel.FeedModel
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.api.model.LightboxSequenceDataSourceModel.LocalAlbumModel
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.api.model.LightboxSequenceDataSourceModel.SingleItemModel
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.api.model.LightboxSequenceDataSourceModel.TrashModel
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.ReceivedDetails
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.ShowMedia
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.MediaItemTypeState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.local.domain.api.usecase.LocalAlbumUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaCollectionModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.GroupIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemGroupModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemInstanceModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemSyncStateModel.DOWNLOADING
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemSyncStateModel.REMOTE_ONLY
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemSyncStateModel.SYNCED
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalMediaFolder
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.portfolio.domain.api.usecase.PortfolioUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadMediaItemTest {

    private val hash = MediaItemHashModel(Md5Hash("hash"), 1)
    private val context: LightboxActionsContext = mockk(relaxed = true) {
        every { currentMediaId } returns MutableSharedFlow(1)
    }

    private suspend fun showsShareIcon(id: MediaIdModel<*>): Boolean {
        val action = LoadMediaItem(id, hash, SingleItemModel)
        val media = with(action) { context.handle(mockk()) }.first() as ShowMedia
        return media.mediaItemStates.single().showShareIcon
    }

    private suspend fun showMedia(
        id: MediaIdModel<*>,
        dataSource: LightboxSequenceDataSourceModel,
    ) = with(LoadMediaItem(id, hash, dataSource)) { context.handle(mockk()) }.first() as ShowMedia

    private fun local(isVideo: Boolean) = LocalIdModel(1, 1, isVideo, "content://media/1", "", hash)

    private fun remote(isVideo: Boolean) = RemoteIdModel("remote", isVideo, hash)

    @Test
    fun `shows the share icon for local videos`() = runTest {
        assertTrue(showsShareIcon(local(isVideo = true)))
    }

    @Test
    fun `shows the share icon for photos`() = runTest {
        assertTrue(showsShareIcon(local(isVideo = false)))
        assertTrue(showsShareIcon(remote(isVideo = false)))
    }

    @Test
    fun `hides the share icon for videos only on the server`() = runTest {
        assertFalse(showsShareIcon(remote(isVideo = true)))
    }

    @Test
    fun `shows the delete permanently button in the trash lightbox`() = runTest {
        val item = showMedia(remote(isVideo = false), TrashModel).mediaItemStates.single()
        assertTrue(item.showDeletePermanentlyButton)
        assertFalse(item.showDeleteButton)
        verify { context.mediaItemTypeState = MediaItemTypeState.TRASHED }
    }

    @Test
    fun `hides the delete permanently button outside the trash`() = runTest {
        assertFalse(showMedia(remote(isVideo = false), FeedModel).mediaItemStates.single().showDeletePermanentlyButton)
        assertFalse(showMedia(remote(isVideo = false), SingleItemModel).mediaItemStates.single().showDeletePermanentlyButton)
    }

    @Test
    fun `refreshes and delivers remote details using the resolved synced group id in local album`() = runTest {
        val localId = local(isVideo = false)
        val remoteId = remote(isVideo = false)
        val groupItem = MediaItemGroupModel(
            remoteInstance = MediaItemInstanceModel(remoteId, hash),
            localInstances = setOf(MediaItemInstanceModel(localId, hash)),
        )
        val details = LightboxDetailsModel(
            remotePaths = setOf("/photos/remote.jpg"),
            localPaths = setOf("/storage/emulated/0/DCIM/local.jpg"),
        )
        val localAlbumUseCase: LocalAlbumUseCase = mockk {
            every { observeLocalAlbum(7) } returns flowOf(
                LocalMediaFolder(7, "Camera") to listOf(
                    MediaCollectionModel("day", listOf(groupItem), "Today")
                )
            )
        }
        val serverUseCase: ServerUseCase = mockk {
            every { observeMaybeServerUrl() } returns flowOf("https://photos.example.com")
        }
        val portfolioUseCase: PortfolioUseCase = mockk(relaxed = true) {
            every { observeIndividualPortfolioItems() } returns flowOf(emptyList())
        }
        val lightboxUseCase: LightboxUseCase = mockk {
            every { observeLightboxItemDetails(hash) } returns flowOf(details)
            coEvery { refreshMediaDetails(any(), hash) } returns Ok(Unit)
        }
        val resolvedContext: LightboxActionsContext = mockk(relaxed = true) {
            every { currentMediaId } returns MutableSharedFlow(1)
            every { this@mockk.localAlbumUseCase } returns localAlbumUseCase
            every { this@mockk.serverUseCase } returns serverUseCase
            every { this@mockk.portfolioUseCase } returns portfolioUseCase
            every { this@mockk.lightboxUseCase } returns lightboxUseCase
            every { any<List<SingleMediaItemState>>().find(any()) } answers {
                val list = firstArg<List<SingleMediaItemState>>()
                val target = secondArg<MediaIdModel<*>>()
                val idx = list.indexOfFirst { it.id.matches(target) }
                if (idx >= 0) idx to list[idx] else null
            }
        }

        val received = with(LoadMediaItem(localId, hash, LocalAlbumModel(7))) {
            resolvedContext.handle(mockk())
        }.filterIsInstance<ReceivedDetails>().first()

        assertEquals(GroupIdModel(listOf(remoteId, localId), false, hash), received.id)
        assertEquals(setOf("/photos/remote.jpg"), received.details.remotePaths)
        coVerify(timeout = 2000) {
            lightboxUseCase.refreshMediaDetails(GroupIdModel(listOf(remoteId, localId), false, hash), hash)
        }
    }

    @Test
    fun `updates lightbox sync icon from remote only to synced after restoring a feed photo`() = runTest {
        val remoteId = remote(isVideo = false)
        val localId = local(isVideo = false)
        val feedFlow = MutableStateFlow(
            listOf(MediaCollectionModel("day", listOf(MediaItemInstanceModel(remoteId, hash)), "Today"))
        )
        val feedUseCase: FeedUseCase = mockk {
            every { observeFeed(FeedFetchTypeModel.ONLY_WITH_DATES, false) } returns feedFlow
        }
        val serverUseCase: ServerUseCase = mockk {
            every { observeMaybeServerUrl() } returns flowOf("https://photos.example.com")
        }
        val lightboxUseCase: LightboxUseCase = mockk {
            every { observeLightboxItemDetails(hash) } returns flowOf(LightboxDetailsModel())
            coEvery { refreshMediaDetails(any(), hash) } returns Ok(Unit)
        }
        val resolvedContext: LightboxActionsContext = mockk(relaxed = true) {
            every { currentMediaId } returns MutableSharedFlow(1)
            every { this@mockk.feedUseCase } returns feedUseCase
            every { this@mockk.serverUseCase } returns serverUseCase
            every { this@mockk.lightboxUseCase } returns lightboxUseCase
            every { any<List<SingleMediaItemState>>().find(any()) } answers {
                val list = firstArg<List<SingleMediaItemState>>()
                val target = secondArg<MediaIdModel<*>>()
                val idx = list.indexOfFirst { it.id.matches(target) }
                if (idx >= 0) idx to list[idx] else null
            }
        }
        val emissions = mutableListOf<ShowMedia>()
        val collector = launch {
            with(LoadMediaItem(remoteId, hash, FeedModel)) {
                resolvedContext.handle(mockk())
            }.filterIsInstance<ShowMedia>().take(4).toList(emissions)
        }
        testScheduler.runCurrent()
        feedFlow.value = listOf(
            MediaCollectionModel("day", listOf(MediaItemInstanceModel(remoteId.toDownloading(), hash)), "Today")
        )
        testScheduler.runCurrent()
        feedFlow.value = listOf(
            MediaCollectionModel(
                "day",
                listOf(
                    MediaItemGroupModel(
                        remoteInstance = MediaItemInstanceModel(remoteId, hash),
                        localInstances = setOf(MediaItemInstanceModel(localId, hash)),
                    )
                ),
                "Today",
            )
        )
        collector.join()

        val states = emissions.map { it.mediaItemStates[it.index] }
        assertEquals(listOf(REMOTE_ONLY, REMOTE_ONLY, DOWNLOADING, SYNCED), states.map { it.mediaItemSyncState })
        assertTrue(states.last().showEditIcon)
    }
}
