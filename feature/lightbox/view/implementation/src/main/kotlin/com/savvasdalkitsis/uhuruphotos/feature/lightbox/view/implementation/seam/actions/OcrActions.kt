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
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.SetOcrOverlayActive
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.SetSelectedOcrBlocks
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.LightboxMutation.SetShowOcrTextSheet
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxState
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.copied_to_clipboard

data object ToggleOcrOverlay : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> {
        if (state.ocrOverlayActive) return flowOf(SetOcrOverlayActive(false))
        if (state.media.isEmpty()) return flowOf()
        val item = state.currentMediaItem
        return when {
            item.hasOcrBlocks -> flowOf(SetOcrOverlayActive(true))
            item.hasOcrText -> flowOf(SetShowOcrTextSheet(true))
            else -> flowOf()
        }
    }
}

data object ExitOcrOverlay : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> =
        flowOf(SetOcrOverlayActive(false))
}

data class ToggleOcrBlockSelection(val blockId: Int) : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> {
        val current = state.selectedOcrBlockIds
        val updated = if (blockId in current) current - blockId else current + blockId
        return flowOf(SetSelectedOcrBlocks(updated.toImmutableSet()))
    }
}

data class SelectOcrBlocks(val blockIds: Set<Int>) : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> =
        flowOf(SetSelectedOcrBlocks(blockIds.toImmutableSet()))
}

data object ToggleSelectAllOcrBlocks : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> {
        if (state.media.isEmpty()) return flowOf()
        val allIds = state.currentMediaItem.details.ocr?.blocks?.map { it.id }?.toSet().orEmpty()
        val updated = if (allIds.isNotEmpty() && state.selectedOcrBlockIds.containsAll(allIds)) {
            persistentSetOf()
        } else {
            allIds.toImmutableSet()
        }
        return flowOf(SetSelectedOcrBlocks(updated))
    }
}

data class CopyOcrText(val explicitText: String? = null) : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> = flow {
        val text = resolveOcrText(state, explicitText)
        if (text.isNotBlank()) {
            copyToClipBoard(text)
            toaster.show(string.copied_to_clipboard)
        }
    }
}

data class ShareOcrText(val explicitText: String? = null) : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> = flow {
        val text = resolveOcrText(state, explicitText)
        if (text.isNotBlank()) {
            sharePlainText(text)
        }
    }
}

data object ShowOcrTextSheet : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> =
        flowOf(SetShowOcrTextSheet(true))
}

data object HideOcrTextSheet : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> =
        flowOf(SetShowOcrTextSheet(false))
}

data class OpenOcrEntity(val uri: String) : LightboxAction() {

    override fun LightboxActionsContext.handle(state: LightboxState): Flow<LightboxMutation> = flow {
        if (uri.isNotBlank()) {
            openExternalUri(uri)
        }
    }
}

private fun resolveOcrText(state: LightboxState, explicitText: String?): String {
    if (!explicitText.isNullOrBlank()) return explicitText
    if (state.media.isEmpty()) return ""
    return state.currentMediaItem.details.ocr
        ?.textForSelection(state.selectedOcrBlockIds)
        .orEmpty()
}
