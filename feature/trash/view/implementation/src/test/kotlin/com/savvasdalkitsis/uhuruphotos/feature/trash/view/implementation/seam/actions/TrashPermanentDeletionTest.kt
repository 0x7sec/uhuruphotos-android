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
package com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.actions

import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.settings.domain.api.usecase.SettingsUseCase
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.TrashActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.TrashMutation.HideConfirmationDialogs
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.TrashMutation.SetDeleting
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.TrashMutation.ShowDeleteSelectionConfirmationDialog
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.TrashMutation.ShowEmptyTrashConfirmationDialog
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.state.TrashState
import com.savvasdalkitsis.uhuruphotos.foundation.biometrics.api.usecase.BiometricsUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import usecase.ToasterUseCase

class TrashPermanentDeletionTest {

    private val mediaUseCase: MediaUseCase = mockk(relaxed = true) {
        coEvery { emptyTrash() } returns true
    }
    private val remoteMediaUseCase: RemoteMediaUseCase = mockk(relaxed = true) {
        coEvery { deleteMediaItemsNow(any()) } returns true
    }
    private val toaster: ToasterUseCase = mockk(relaxed = true)
    private var clearSelectionCalled = false
    private val context = TrashActionsContext(
        settingsUseCase = mockk<SettingsUseCase>(relaxed = true),
        biometricsUseCase = mockk<BiometricsUseCase>(relaxed = true),
        mediaUseCase = mediaUseCase,
        remoteMediaUseCase = remoteMediaUseCase,
        toaster = toaster,
        navigator = mockk<Navigator>(relaxed = true),
    ).apply {
        clearSelection = { clearSelectionCalled = true }
    }

    @Test
    fun `asks for empty trash confirmation`() = runTest {
        val mutations = with(AskForEmptyTrash) { context.handle(TrashState()) }.toList()

        assertEquals(listOf<Any>(ShowEmptyTrashConfirmationDialog), mutations)
    }

    @Test
    fun `empties the trash and clears the selection`() = runTest {
        val mutations = with(EmptyTrash) { context.handle(TrashState()) }.toList()

        assertEquals(listOf<Any>(HideConfirmationDialogs, SetDeleting(true), SetDeleting(false)), mutations)
        coVerify { mediaUseCase.emptyTrash() }
        assertTrue(clearSelectionCalled)
        verify(exactly = 0) { toaster.show(any()) }
    }

    @Test
    fun `shows an error when emptying the trash fails`() = runTest {
        coEvery { mediaUseCase.emptyTrash() } returns false

        with(EmptyTrash) { context.handle(TrashState()) }.toList()

        verify { toaster.show(any()) }
    }

    @Test
    fun `asks for confirmation before deleting selected trash items`() = runTest {
        val mutations = with(AskForDeleteSelectedCels) { context.handle(TrashState()) }.toList()

        assertEquals(listOf<Any>(ShowDeleteSelectionConfirmationDialog), mutations)
    }

    @Test
    fun `permanently deletes the selected trash items and clears the selection`() = runTest {
        val ids = setOf("photo-1", "photo-2")

        val mutations = with(DeleteSelectedCels(ids)) { context.handle(TrashState()) }.toList()

        assertEquals(listOf<Any>(HideConfirmationDialogs, SetDeleting(true), SetDeleting(false)), mutations)
        coVerify { remoteMediaUseCase.deleteMediaItemsNow(ids) }
        assertTrue(clearSelectionCalled)
        verify(exactly = 0) { toaster.show(any()) }
    }

    @Test
    fun `does not delete anything and shows an error when the selection is empty`() = runTest {
        val mutations = with(DeleteSelectedCels(emptySet())) { context.handle(TrashState()) }.toList()

        assertEquals(listOf<Any>(HideConfirmationDialogs, SetDeleting(true), SetDeleting(false)), mutations)
        coVerify(exactly = 0) { remoteMediaUseCase.deleteMediaItemsNow(any()) }
        verify { toaster.show(any()) }
    }

    @Test
    fun `shows an error when deleting the selected trash items fails`() = runTest {
        coEvery { remoteMediaUseCase.deleteMediaItemsNow(any()) } returns false

        with(DeleteSelectedCels(setOf("photo-1"))) { context.handle(TrashState()) }.toList()

        verify { toaster.show(any()) }
    }

    @Test
    fun `hides trash dialogs`() = runTest {
        val state = TrashState(
            showEmptyTrashConfirmationDialog = true,
            showDeleteSelectionConfirmationDialog = true,
        )

        val mutations = with(HideTrashDialogs) { context.handle(state) }.toList()

        assertEquals(listOf<Any>(HideConfirmationDialogs), mutations)
        val reduced = mutations.fold(state) { acc, mutation -> mutation.reduce(acc) }
        assertFalse(reduced.showEmptyTrashConfirmationDialog)
        assertFalse(reduced.showDeleteSelectionConfirmationDialog)
    }
}
