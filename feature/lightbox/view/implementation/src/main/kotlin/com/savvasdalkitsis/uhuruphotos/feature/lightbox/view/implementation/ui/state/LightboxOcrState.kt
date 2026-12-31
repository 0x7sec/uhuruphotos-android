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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state

import android.os.Parcelable
import androidx.compose.runtime.Immutable
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.OcrDataModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.parcelize.Parcelize

@Immutable
@Parcelize
data class LightboxOcrPointState(
    val x: Float,
    val y: Float,
) : Parcelable

@Immutable
@Parcelize
data class LightboxOcrBlockState(
    val id: Int,
    val text: String,
    val topLeft: LightboxOcrPointState,
    val topRight: LightboxOcrPointState,
    val bottomRight: LightboxOcrPointState,
    val bottomLeft: LightboxOcrPointState,
    val confidence: Float? = null,
) : Parcelable

@Immutable
@Parcelize
data class LightboxOcrState(
    val fullText: String = "",
    val blocks: ImmutableList<LightboxOcrBlockState> = persistentListOf(),
) : Parcelable {

    val hasText: Boolean get() = fullText.isNotBlank() || blocks.isNotEmpty()
    val hasBlocks: Boolean get() = blocks.isNotEmpty()

    fun textForSelection(selectedIds: ImmutableSet<Int>): String {
        if (selectedIds.isEmpty()) {
            return fullText.ifBlank { blocks.joinToString("\n") { it.text } }
        }
        return blocks
            .filter { it.id in selectedIds }
            .joinToString("\n") { it.text }
            .ifBlank { fullText }
    }
}

fun OcrDataModel.toLightboxOcrState() = LightboxOcrState(
    fullText = fullText,
    blocks = blocks.map { block ->
        LightboxOcrBlockState(
            id = block.id,
            text = block.text,
            topLeft = LightboxOcrPointState(block.topLeft.x, block.topLeft.y),
            topRight = LightboxOcrPointState(block.topRight.x, block.topRight.y),
            bottomRight = LightboxOcrPointState(block.bottomRight.x, block.bottomRight.y),
            bottomLeft = LightboxOcrPointState(block.bottomLeft.x, block.bottomLeft.y),
            confidence = block.confidence,
        )
    }.toImmutableList(),
)
