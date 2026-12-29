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

import android.content.ClipboardManager
import android.content.Context
import com.savvasdalkitsis.uhuruphotos.feature.album.auto.domain.api.usecase.AutoAlbumUseCase
import com.savvasdalkitsis.uhuruphotos.feature.album.user.domain.api.usecase.UserAlbumUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.api.usecase.FeedUseCase
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.domain.api.usecase.LightboxUseCase
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.FinishedLoading
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.HideAllConfirmationDialogs
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.Loading
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.RemoveMediaItemFromSource
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.ShowDeletePermanentlyConfirmationDialog
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.local.domain.api.usecase.LocalAlbumUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MetadataUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaDeletionUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.memories.domain.api.usecase.MemoriesUseCase
import com.savvasdalkitsis.uhuruphotos.feature.person.domain.api.usecase.PersonUseCase
import com.savvasdalkitsis.uhuruphotos.feature.portfolio.domain.api.usecase.PortfolioUseCase
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.api.usecase.SearchUseCase
import com.savvasdalkitsis.uhuruphotos.feature.trash.domain.api.usecase.TrashUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import com.savvasdalkitsis.uhuruphotos.foundation.share.api.usecase.ShareUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.usecase.UiUseCase
import com.savvasdalktsis.uhuruphotos.feature.download.domain.api.usecase.DownloadUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.joda.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Test
import usecase.ToasterUseCase

class DeleteMediaItemPermanentlyTest {

    private val hash = MediaItemHashModel(Md5Hash("photo"), 1)
    private val id = RemoteIdModel("photo", false, hash)
    private val remoteMediaUseCase: RemoteMediaUseCase = mockk(relaxed = true) {
        coEvery { deleteMediaItemNow("photo") } returns true
    }
    private val toaster: ToasterUseCase = mockk(relaxed = true)
    private val navigator: Navigator = mockk(relaxed = true)
    private val uiUseCase: UiUseCase = mockk(relaxed = true)
    private val context = LightboxActionsContext(
        mediaUseCase = mockk<MediaUseCase>(relaxed = true),
        downloadUseCase = mockk<DownloadUseCase>(relaxed = true),
        uploadUseCase = mockk<UploadUseCase>(relaxed = true),
        personUseCase = mockk<PersonUseCase>(relaxed = true),
        feedUseCase = mockk<FeedUseCase>(relaxed = true),
        memoriesUseCase = mockk<MemoriesUseCase>(relaxed = true),
        searchUseCase = mockk<SearchUseCase>(relaxed = true),
        localAlbumUseCase = mockk<LocalAlbumUseCase>(relaxed = true),
        metadataUseCase = mockk<MetadataUseCase>(relaxed = true),
        userAlbumUseCase = mockk<UserAlbumUseCase>(relaxed = true),
        autoAlbumUseCase = mockk<AutoAlbumUseCase>(relaxed = true),
        trashUseCase = mockk<TrashUseCase>(relaxed = true),
        remoteMediaUseCase = remoteMediaUseCase,
        portfolioUseCase = mockk<PortfolioUseCase>(relaxed = true),
        localMediaUseCase = mockk<LocalMediaUseCase>(relaxed = true),
        displayingDateTimeFormat = mockk<DateTimeFormatter>(relaxed = true),
        context = mockk<Context>(relaxed = true),
        uiUseCase = uiUseCase,
        shareUseCase = mockk<ShareUseCase>(relaxed = true),
        toaster = toaster,
        navigator = navigator,
        clipboardManager = mockk<ClipboardManager>(relaxed = true),
        localMediaDeletionUseCase = mockk<LocalMediaDeletionUseCase>(relaxed = true),
        serverUseCase = mockk<ServerUseCase>(relaxed = true),
        lightboxUseCase = mockk<LightboxUseCase>(relaxed = true),
    )

    private val state = LightboxState(
        media = persistentListOf(SingleMediaItemState(id = id, mediaHash = hash)),
    )

    @Test
    fun `asks for permanent deletion confirmation`() = runTest {
        val mutations = with(AskForMediaItemPermanentDeletion) { context.handle(state) }.toList()

        assertEquals(listOf<Any>(ShowDeletePermanentlyConfirmationDialog), mutations)
    }

    @Test
    fun `permanently deletes a trashed item and removes it from the source`() = runTest {
        val mutations = with(DeleteMediaItemPermanently) { context.handle(state) }.toList()

        assertEquals(
            listOf<Any>(Loading, HideAllConfirmationDialogs, FinishedLoading, RemoveMediaItemFromSource(id)),
            mutations,
        )
        coVerify { remoteMediaUseCase.deleteMediaItemNow("photo") }
        verify { uiUseCase.setSystemBarsVisibility(true) }
        verify { navigator.navigateUp() }
    }

    @Test
    fun `shows an error and keeps the item when permanent deletion fails`() = runTest {
        coEvery { remoteMediaUseCase.deleteMediaItemNow("photo") } returns false

        val mutations = with(DeleteMediaItemPermanently) { context.handle(state) }.toList()

        assertEquals(listOf<Any>(Loading, HideAllConfirmationDialogs, FinishedLoading), mutations)
        verify { toaster.show(any()) }
    }
}
