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
package com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.actions

import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumMutation.HideUploadDialogs
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumMutation.ShowCannotCheckUploadStatusDialog
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumMutation.ShowCannotUploadDialog
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumMutation.ShowUpsellDialog
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.ui.state.LocalAlbumState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.portfolio.domain.api.usecase.PortfolioUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import usecase.ToasterUseCase

class BackupSelectedCelsTest {

    private val hash = MediaItemHashModel(Md5Hash("hash"), 1)
    private val uploadUseCase: UploadUseCase = mockk(relaxed = true)
    private val portfolioUseCase: PortfolioUseCase = mockk(relaxed = true) {
        every { getPublishedFolderIds() } returns emptySet()
    }
    private var selectionCleared = false
    private val context = LocalAlbumActionsContext(
        localMediaUseCase = mockk<LocalMediaUseCase>(relaxed = true),
        portfolioUseCase = portfolioUseCase,
        settingsUIUseCase = mockk(relaxed = true),
        uploadUseCase = uploadUseCase,
        navigator = mockk<Navigator>(relaxed = true),
        toaster = mockk<ToasterUseCase>(relaxed = true),
    ).apply {
        clearSelection = { selectionCleared = true }
    }

    private fun local(id: Long, folderId: Int) =
        LocalIdModel(id, folderId, false, "content://media/$id", "", hash)

    private fun remote(id: String) = RemoteIdModel(id, false, hash)

    @Test
    fun `uploads selected local cels and publishes them to the feed`() = runTest {
        coEvery { uploadUseCase.canUpload() } returns UploadCapability.CanUpload

        with(BackupSelectedCels(setOf(local(1, 7)))) { context.handle(LocalAlbumState()) }.toList()

        coVerify { uploadUseCase.markAsUploading(items = arrayOf(UploadItem(1, "content://media/1"))) }
        verify { portfolioUseCase.publishItemToPortfolio(1, 7, true) }
        assertTrue(selectionCleared)
    }

    @Test
    fun `skips items that already exist on the server`() = runTest {
        coEvery { uploadUseCase.canUpload() } returns UploadCapability.CanUpload

        with(BackupSelectedCels(setOf(remote("remote")))) { context.handle(LocalAlbumState()) }.toList()

        coVerify(exactly = 0) { uploadUseCase.markAsUploading(items = anyVararg()) }
        verify(exactly = 0) { portfolioUseCase.publishItemToPortfolio(any(), any(), any()) }
        assertTrue(selectionCleared)
    }

    @Test
    fun `does not publish items from folders that are already published`() = runTest {
        coEvery { uploadUseCase.canUpload() } returns UploadCapability.CanUpload
        every { portfolioUseCase.getPublishedFolderIds() } returns setOf(7)

        with(BackupSelectedCels(setOf(local(1, 7)))) { context.handle(LocalAlbumState()) }.toList()

        verify(exactly = 0) { portfolioUseCase.publishItemToPortfolio(any(), any(), any()) }
        coVerify { uploadUseCase.markAsUploading(items = arrayOf(UploadItem(1, "content://media/1"))) }
    }

    @Test
    fun `shows the cannot upload dialog when uploading is not allowed`() = runTest {
        coEvery { uploadUseCase.canUpload() } returns UploadCapability.CannotUpload

        val mutations = with(BackupSelectedCels(setOf(local(1, 7)))) { context.handle(LocalAlbumState()) }.toList()

        assertEquals(listOf(ShowCannotUploadDialog), mutations)
        verify(exactly = 0) { portfolioUseCase.publishItemToPortfolio(any(), any(), any()) }
        coVerify(exactly = 0) { uploadUseCase.markAsUploading(items = anyVararg()) }
    }

    @Test
    fun `shows the cannot check dialog when the capability cannot be verified`() = runTest {
        coEvery { uploadUseCase.canUpload() } returns UploadCapability.UnableToCheck

        val mutations = with(BackupSelectedCels(setOf(local(1, 7)))) { context.handle(LocalAlbumState()) }.toList()

        assertEquals(listOf(ShowCannotCheckUploadStatusDialog), mutations)
    }

    @Test
    fun `shows the upsell dialog when there is no server`() = runTest {
        coEvery { uploadUseCase.canUpload() } returns UploadCapability.NotSetUpWithAServer

        val mutations = with(BackupSelectedCels(setOf(local(1, 7)))) { context.handle(LocalAlbumState()) }.toList()

        assertEquals(listOf(ShowUpsellDialog(true)), mutations)
    }

    @Test
    fun `dismissing upload dialogs hides both error dialogs`() {
        assertEquals(
            LocalAlbumState(showCannotUploadDialog = false, showCannotCheckUploadStatusDialog = false, showUpsellDialog = true),
            HideUploadDialogs.reduce(
                LocalAlbumState(showCannotUploadDialog = true, showCannotCheckUploadStatusDialog = true, showUpsellDialog = true)
            ),
        )
    }
}
