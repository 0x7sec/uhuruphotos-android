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

import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.FinishedLoading
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.Loading
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.ShowCannotUploadDialog
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemSyncStateModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemSyncStateModel.LOCAL_ONLY
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.portfolio.domain.api.usecase.PortfolioUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class UploadToServerTest {

    private val hash = MediaItemHashModel(Md5Hash("hash"), 1)
    private val uploadUseCase: UploadUseCase = mockk(relaxed = true) {
        coEvery { canUpload() } returns UploadCapability.CanUpload
    }
    private val portfolioUseCase: PortfolioUseCase = mockk(relaxed = true) {
        every { getPublishedFolderIds() } returns emptySet()
    }
    private val context: LightboxActionsContext = mockk(relaxed = true) {
        every { this@mockk.uploadUseCase } returns this@UploadToServerTest.uploadUseCase
        every { this@mockk.portfolioUseCase } returns this@UploadToServerTest.portfolioUseCase
    }

    private fun contextWithLocalAlbum(folderId: Int, isLocalAlbum: Boolean = true): LightboxActionsContext =
        mockk(relaxed = true) {
            every { this@mockk.uploadUseCase } returns this@UploadToServerTest.uploadUseCase
            every { this@mockk.portfolioUseCase } returns this@UploadToServerTest.portfolioUseCase
            every { this@mockk.localAlbumFolderId } returns if (isLocalAlbum) folderId else null
        }

    private fun state(folderId: Int, syncState: MediaItemSyncStateModel = LOCAL_ONLY) = SingleMediaItemState(
        id = LocalIdModel(1, folderId, false, "content://media/1", "", hash),
        mediaItemSyncState = syncState,
    )

    @Test
    fun `publishes to the feed when backing up from a local album`() = runTest {
        verifyPublishBehaviour(folderId = 7, folderIdToPublish = 7)
    }

    @Test
    fun `does not publish when the album is already published`() = runTest {
        every { portfolioUseCase.getPublishedFolderIds() } returns setOf(7)
        verifyPublishBehaviour(folderId = 7, folderIdToPublish = null)
    }

    @Test
    fun `does not publish when not viewing a local album`() = runTest {
        verifyPublishBehaviour(folderId = 7, folderIdToPublish = null)
    }

    private suspend fun verifyPublishBehaviour(folderId: Int, folderIdToPublish: Int?) {
        val actionsContext = contextWithLocalAlbum(folderId, folderIdToPublish != null)
        with(UploadToServer(state(folderId))) { actionsContext.handle(LightboxState()) }.toList()

        if (folderIdToPublish != null) {
            verify { portfolioUseCase.publishItemToPortfolio(1, folderIdToPublish, true) }
        } else {
            verify(exactly = 0) { portfolioUseCase.publishItemToPortfolio(any(), any(), any()) }
        }
        coVerify { uploadUseCase.markAsUploading(items = arrayOf(UploadItem(1, "content://media/1"))) }
    }

    @Test
    fun `emits loading then finished and shows the cannot upload dialog`() = runTest {
        coEvery { uploadUseCase.canUpload() } returns UploadCapability.CannotUpload

        val mutations = with(UploadToServer(state(7))) { contextWithLocalAlbum(7).handle(LightboxState()) }.toList()

        assertEquals(listOf(Loading, ShowCannotUploadDialog, FinishedLoading), mutations)
        verify(exactly = 0) { portfolioUseCase.publishItemToPortfolio(any(), any(), any()) }
    }

    @Test
    fun `does nothing for items that are already on the server`() = runTest {
        val mutations = with(UploadToServer(state(7, MediaItemSyncStateModel.SYNCED))) {
            context.handle(LightboxState())
        }.toList()

        assertEquals(emptyList<Any>(), mutations)
        verify(exactly = 0) { portfolioUseCase.publishItemToPortfolio(any(), any(), any()) }
    }
}
