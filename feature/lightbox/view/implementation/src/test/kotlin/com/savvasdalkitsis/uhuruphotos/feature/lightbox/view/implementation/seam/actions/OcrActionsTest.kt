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
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.ResetOcrState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.SetOcrOverlayActive
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.SetSelectedOcrBlocks
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.SetShowOcrTextSheet
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxDetailsState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrBlockState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrPointState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import usecase.ToasterUseCase

class OcrActionsTest {

    private val hash = MediaItemHashModel(Md5Hash("hash1"), 1)
    private val block0 = LightboxOcrBlockState(
        id = 0,
        text = "First line",
        topLeft = LightboxOcrPointState(0.1f, 0.1f),
        topRight = LightboxOcrPointState(0.5f, 0.1f),
        bottomRight = LightboxOcrPointState(0.5f, 0.2f),
        bottomLeft = LightboxOcrPointState(0.1f, 0.2f),
    )
    private val block1 = LightboxOcrBlockState(
        id = 1,
        text = "Second line",
        topLeft = LightboxOcrPointState(0.1f, 0.3f),
        topRight = LightboxOcrPointState(0.6f, 0.3f),
        bottomRight = LightboxOcrPointState(0.6f, 0.4f),
        bottomLeft = LightboxOcrPointState(0.1f, 0.4f),
    )

    private fun photoState(ocr: LightboxOcrState? = LightboxOcrState("First line\nSecond line", persistentListOf(block0, block1))) =
        LightboxState(
            media = persistentListOf(
                SingleMediaItemState(
                    id = RemoteIdModel("photo-1", false, hash),
                    details = LightboxDetailsState(ocr = ocr),
                    mediaHash = hash,
                )
            )
        )

    @Test
    fun `toggles overlay for photo with blocks and opens text sheet for text-only photo`() = runTest {
        val context: LightboxActionsContext = mockk(relaxed = true)

        val enable = with(ToggleOcrOverlay) { context.handle(photoState()) }.toList()
        assertEquals(listOf(SetOcrOverlayActive(true)), enable)

        val disable = with(ToggleOcrOverlay) { context.handle(photoState().copy(ocrOverlayActive = true)) }.toList()
        assertEquals(listOf(SetOcrOverlayActive(false)), disable)

        val textOnly = photoState(LightboxOcrState(fullText = "Receipt total", blocks = persistentListOf()))
        val sheet = with(ToggleOcrOverlay) { context.handle(textOnly) }.toList()
        assertEquals(listOf(SetShowOcrTextSheet(true)), sheet)
    }

    @Test
    fun `toggles individual block selection and select all clear`() = runTest {
        val context: LightboxActionsContext = mockk(relaxed = true)
        val initial = photoState().copy(ocrOverlayActive = true)

        val added = with(ToggleOcrBlockSelection(1)) { context.handle(initial) }.toList()
        assertEquals(listOf(SetSelectedOcrBlocks(persistentSetOf(1))), added)

        val removed = with(ToggleOcrBlockSelection(1)) {
            context.handle(initial.copy(selectedOcrBlockIds = persistentSetOf(1)))
        }.toList()
        assertEquals(listOf(SetSelectedOcrBlocks(persistentSetOf())), removed)

        val selectedAll = with(ToggleSelectAllOcrBlocks) { context.handle(initial) }.toList()
        assertEquals(listOf(SetSelectedOcrBlocks(persistentSetOf(0, 1))), selectedAll)

        val clearedAll = with(ToggleSelectAllOcrBlocks) {
            context.handle(initial.copy(selectedOcrBlockIds = persistentSetOf(0, 1)))
        }.toList()
        assertEquals(listOf(SetSelectedOcrBlocks(persistentSetOf())), clearedAll)
    }

    @Test
    fun `copies and shares selected blocks or full text when none selected`() = runTest {
        val toaster: ToasterUseCase = mockk(relaxed = true)
        val context: LightboxActionsContext = mockk(relaxed = true) {
            every { this@mockk.toaster } returns toaster
        }

        with(CopyOcrText()) {
            context.handle(photoState().copy(selectedOcrBlockIds = persistentSetOf(1)))
        }.toList()
        verify { context.copyToClipBoard("Second line") }
        verify(exactly = 1) { toaster.show(any()) }

        with(ShareOcrText()) { context.handle(photoState()) }.toList()
        verify { context.sharePlainText("First line\nSecond line") }

        with(OpenOcrEntity("https://example.com")) { context.handle(photoState()) }.toList()
        verify { context.openExternalUri("https://example.com") }
    }

    @Test
    fun `changing page resets active ocr overlay and selection`() = runTest {
        val context: LightboxActionsContext = mockk(relaxed = true) {
            every { currentMediaId } returns MutableSharedFlow(1)
        }
        val activeState = photoState().copy(
            ocrOverlayActive = true,
            selectedOcrBlockIds = persistentSetOf(0),
            showOcrTextSheet = true,
        )

        val mutations = with(ChangedToPage(0)) { context.handle(activeState) }.toList()

        assertEquals(listOf(ResetOcrState), mutations)
        val reduced = ResetOcrState.reduce(activeState)
        assertFalse(reduced.ocrOverlayActive)
        assertFalse(reduced.showOcrTextSheet)
        assertTrue(reduced.selectedOcrBlockIds.isEmpty())
    }
}
