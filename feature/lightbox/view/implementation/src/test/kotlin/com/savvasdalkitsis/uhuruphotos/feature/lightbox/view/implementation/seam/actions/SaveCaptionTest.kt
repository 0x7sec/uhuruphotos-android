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

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.domain.api.usecase.LightboxUseCase
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.SavingCaption
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import usecase.ToasterUseCase

class SaveCaptionTest {

    private val hash = MediaItemHashModel(Md5Hash("hash1"), 1)
    private val item = SingleMediaItemState(
        id = RemoteIdModel("remote-1", false, hash),
        mediaHash = hash,
    )

    @Test
    fun `emits saving mutations and delegates to LightboxUseCase`() = runTest {
        val lightboxUseCase: LightboxUseCase = mockk {
            coEvery { saveCaption(item.id, hash, "My caption") } returns Ok(Unit)
        }
        val toaster: ToasterUseCase = mockk(relaxed = true)
        val context: LightboxActionsContext = mockk(relaxed = true) {
            every { this@mockk.lightboxUseCase } returns lightboxUseCase
            every { this@mockk.toaster } returns toaster
        }

        val mutations = with(SaveCaption(item, "My caption")) {
            context.handle(LightboxState())
        }.toList()

        assertEquals(listOf(SavingCaption(item.id, true), SavingCaption(item.id, false)), mutations)
        coVerify { lightboxUseCase.saveCaption(item.id, hash, "My caption") }
        verify(exactly = 0) { toaster.show(any()) }
    }

    @Test
    fun `shows toast when saving caption fails`() = runTest {
        val lightboxUseCase: LightboxUseCase = mockk {
            coEvery { saveCaption(item.id, hash, "Bad") } returns Err(RuntimeException("boom"))
        }
        val toaster: ToasterUseCase = mockk(relaxed = true)
        val context: LightboxActionsContext = mockk(relaxed = true) {
            every { this@mockk.lightboxUseCase } returns lightboxUseCase
            every { this@mockk.toaster } returns toaster
        }

        val mutations = with(SaveCaption(item, "Bad")) {
            context.handle(LightboxState())
        }.toList()

        assertEquals(listOf(SavingCaption(item.id, true), SavingCaption(item.id, false)), mutations)
        verify(exactly = 1) { toaster.show(any()) }
    }
}
