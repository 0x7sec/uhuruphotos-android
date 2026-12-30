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

import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.ui.state.FeedMediaItemSyncDisplayState.ALWAYS_ON
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumMutation.ChangeItemSyncDisplay
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.ui.state.LocalAlbumState
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalPermissions
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.portfolio.domain.api.usecase.PortfolioUseCase
import com.savvasdalkitsis.uhuruphotos.feature.settings.domain.api.usecase.SettingsUIUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAlbumLoadTest {

    @Test
    fun `emits item sync display preference when loading a local album`() = runTest {
        val localMediaUseCase: LocalMediaUseCase = mockk(relaxed = true) {
            every { observePermissionsState() } returns flowOf(LocalPermissions.Granted)
            coEvery { getDefaultFolderId() } returns 1
        }
        val portfolioUseCase: PortfolioUseCase = mockk(relaxed = true) {
            every { observePublishedFolderIds() } returns flowOf(emptySet())
        }
        val settingsUIUseCase: SettingsUIUseCase = mockk {
            every { observeFeedMediaItemSyncDisplay() } returns flowOf(ALWAYS_ON)
        }
        val context = LocalAlbumActionsContext(
            localMediaUseCase = localMediaUseCase,
            portfolioUseCase = portfolioUseCase,
            settingsUIUseCase = settingsUIUseCase,
            uploadUseCase = mockk(relaxed = true),
            navigator = mockk(relaxed = true),
            toaster = mockk(relaxed = true),
        )

        val mutations = with(Load(7)) { context.handle(LocalAlbumState()) }.toList()
        val updatedState = mutations.fold(LocalAlbumState()) { acc, mutation -> mutation.reduce(acc) }

        assertTrue(ChangeItemSyncDisplay(ALWAYS_ON) in mutations)
        assertEquals(ALWAYS_ON, updatedState.syncItemDisplay)
    }
}
