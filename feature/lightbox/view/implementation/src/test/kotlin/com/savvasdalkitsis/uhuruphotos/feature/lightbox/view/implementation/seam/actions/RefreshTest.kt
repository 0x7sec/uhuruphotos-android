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
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.domain.api.usecase.LightboxUseCase
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.FinishedLoading
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.FinishedLoadingDetails
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshTest {

    @Test
    fun `finishes loading when refreshed details are unchanged`() = runTest {
        val hash = MediaItemHashModel(Md5Hash("hash1"), 1)
        val item = SingleMediaItemState(id = RemoteIdModel("remote-1", false, hash), mediaHash = hash)
        val state = LightboxState(
            media = kotlinx.collections.immutable.persistentListOf(item),
        )
        val lightboxUseCase: LightboxUseCase = mockk {
            coEvery { refreshMediaDetails(item.id, hash) } returns Ok(Unit)
        }
        val context = LightboxActionsContext(
            mediaUseCase = mockk(relaxed = true),
            downloadUseCase = mockk(relaxed = true),
            uploadUseCase = mockk(relaxed = true),
            personUseCase = mockk(relaxed = true),
            feedUseCase = mockk(relaxed = true),
            memoriesUseCase = mockk(relaxed = true),
            searchUseCase = mockk(relaxed = true),
            localAlbumUseCase = mockk(relaxed = true),
            metadataUseCase = mockk(relaxed = true),
            userAlbumUseCase = mockk(relaxed = true),
            autoAlbumUseCase = mockk(relaxed = true),
            trashUseCase = mockk(relaxed = true),
            remoteMediaUseCase = mockk(relaxed = true),
            portfolioUseCase = mockk(relaxed = true),
            localMediaUseCase = mockk(relaxed = true),
            displayingDateTimeFormat = mockk(relaxed = true),
            context = mockk(relaxed = true),
            uiUseCase = mockk(relaxed = true),
            shareUseCase = mockk(relaxed = true),
            toaster = mockk(relaxed = true),
            navigator = mockk(relaxed = true),
            clipboardManager = mockk(relaxed = true),
            localMediaDeletionUseCase = mockk(relaxed = true),
            serverUseCase = mockk(relaxed = true),
            lightboxUseCase = lightboxUseCase,
        )

        val mutations = with(Refresh) { context.handle(state) }.toList()

        assertTrue("mutations: $mutations", FinishedLoading in mutations)
        assertTrue("mutations: $mutations", FinishedLoadingDetails(item.id) in mutations)
    }
}
