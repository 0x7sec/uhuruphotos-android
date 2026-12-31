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
data class LightboxOcrCursorState(
    val blockIndex: Int,
    val charIndex: Int,
) : Parcelable, Comparable<LightboxOcrCursorState> {

    override fun compareTo(other: LightboxOcrCursorState): Int {
        val byBlock = blockIndex.compareTo(other.blockIndex)
        return if (byBlock != 0) byBlock else charIndex.compareTo(other.charIndex)
    }
}

@Immutable
@Parcelize
data class LightboxOcrSelectionRangeState(
    val start: LightboxOcrCursorState,
    val end: LightboxOcrCursorState,
) : Parcelable {

    val isEmpty: Boolean get() = start == end

    companion object {
        fun ordered(
            first: LightboxOcrCursorState,
            second: LightboxOcrCursorState,
        ): LightboxOcrSelectionRangeState = if (first <= second) {
            LightboxOcrSelectionRangeState(start = first, end = second)
        } else {
            LightboxOcrSelectionRangeState(start = second, end = first)
        }
    }
}

@Immutable
@Parcelize
data class LightboxOcrState(
    val fullText: String = "",
    val blocks: ImmutableList<LightboxOcrBlockState> = persistentListOf(),
) : Parcelable {

    val hasText: Boolean get() = fullText.isNotBlank() || blocks.isNotEmpty()
    val hasBlocks: Boolean get() = blocks.isNotEmpty()

    fun fullSelectionRange(): LightboxOcrSelectionRangeState? {
        if (blocks.isEmpty()) return null
        val lastIndex = blocks.lastIndex
        val lastLength = blocks[lastIndex].text.length
        return LightboxOcrSelectionRangeState(
            start = LightboxOcrCursorState(0, 0),
            end = LightboxOcrCursorState(lastIndex, lastLength),
        )
    }

    fun blockSelectionRange(blockIndex: Int): LightboxOcrSelectionRangeState? {
        val block = blocks.getOrNull(blockIndex) ?: return null
        if (block.text.isEmpty()) return null
        return LightboxOcrSelectionRangeState(
            start = LightboxOcrCursorState(blockIndex, 0),
            end = LightboxOcrCursorState(blockIndex, block.text.length),
        )
    }

    fun isFullSelection(range: LightboxOcrSelectionRangeState?): Boolean {
        val full = fullSelectionRange() ?: return false
        return range != null && normalize(range) == full
    }

    fun textForRange(range: LightboxOcrSelectionRangeState?): String {
        val fallback = fullText.ifBlank { blocks.joinToString("\n") { it.text } }
        val normalized = range?.let(::normalize) ?: return fallback
        if (normalized.isEmpty) return fallback
        return extractSubstring(normalized).ifBlank { fallback }
    }

    fun selectedSubstringOrNull(range: LightboxOcrSelectionRangeState?): String? {
        val normalized = range?.let(::normalize) ?: return null
        if (normalized.isEmpty) return null
        return extractSubstring(normalized).takeIf(String::isNotEmpty)
    }

    fun normalize(range: LightboxOcrSelectionRangeState): LightboxOcrSelectionRangeState? {
        if (blocks.isEmpty()) return null
        val ordered = LightboxOcrSelectionRangeState.ordered(range.start, range.end)
        val clampedStart = clampCursor(ordered.start)
        val clampedEnd = clampCursor(ordered.end)
        return LightboxOcrSelectionRangeState.ordered(clampedStart, clampedEnd)
    }

    private fun clampCursor(cursor: LightboxOcrCursorState): LightboxOcrCursorState {
        val blockIdx = cursor.blockIndex.coerceIn(0, blocks.lastIndex)
        val charIdx = cursor.charIndex.coerceIn(0, blocks[blockIdx].text.length)
        return LightboxOcrCursorState(blockIdx, charIdx)
    }

    private fun extractSubstring(range: LightboxOcrSelectionRangeState): String {
        if (range.start.blockIndex == range.end.blockIndex) {
            return blocks[range.start.blockIndex].text.substring(range.start.charIndex, range.end.charIndex)
        }
        return buildString {
            for (idx in range.start.blockIndex..range.end.blockIndex) {
                if (idx > range.start.blockIndex) append('\n')
                val text = blocks[idx].text
                val from = if (idx == range.start.blockIndex) range.start.charIndex else 0
                val to = if (idx == range.end.blockIndex) range.end.charIndex else text.length
                append(text.substring(from, to))
            }
        }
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
