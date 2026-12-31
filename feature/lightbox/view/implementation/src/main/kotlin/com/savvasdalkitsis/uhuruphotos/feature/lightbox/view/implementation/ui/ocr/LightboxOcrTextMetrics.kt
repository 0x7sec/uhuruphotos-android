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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.ocr

import androidx.compose.ui.geometry.Offset
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrCursorState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrSelectionRangeState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

enum class OcrDragHandle {
    START,
    END,
}

data class OcrHandleAnchor(
    val handle: OcrDragHandle,
    val caretTop: Offset,
    val caretBottom: Offset,
    val knobCenter: Offset,
    val angleDegrees: Float,
) {
    val caretMidpoint: Offset
        get() = Offset(
            x = (caretTop.x + caretBottom.x) * 0.5f,
            y = (caretTop.y + caretBottom.y) * 0.5f,
        )
}

data class OcrSelectionHandles(
    val start: OcrHandleAnchor,
    val end: OcrHandleAnchor,
)

object LightboxOcrTextMetrics {

    private const val NARROW_CHARS = "ilI1.,:;!|'\"` "
    private const val WIDE_CHARS = "WMmw@%&"

    fun charFractions(text: String): FloatArray {
        val len = text.length
        if (len == 0) return floatArrayOf(0f)
        val cumulative = FloatArray(len + 1)
        var total = 0f
        for (i in 0 until len) {
            total += charWeight(text[i])
            cumulative[i + 1] = total
        }
        if (total > 0f) {
            for (i in 1..len) {
                cumulative[i] /= total
            }
        }
        return cumulative
    }

    fun fractionForCharIndex(text: String, charIndex: Int): Float {
        if (text.isEmpty()) return 0f
        val fractions = charFractions(text)
        return fractions[charIndex.coerceIn(0, text.length)]
    }

    fun charIndexForFraction(text: String, fraction: Float): Int {
        if (text.isEmpty()) return 0
        val clamped = fraction.coerceIn(0f, 1f)
        val fractions = charFractions(text)
        var bestIndex = 0
        var bestDelta = Float.MAX_VALUE
        for (i in fractions.indices) {
            val delta = abs(fractions[i] - clamped)
            if (delta < bestDelta) {
                bestDelta = delta
                bestIndex = i
            }
        }
        return bestIndex
    }

    fun alongFraction(point: Offset, block: ProjectedOcrBlock): Float {
        val ux = block.topRight.x - block.topLeft.x
        val uy = block.topRight.y - block.topLeft.y
        val lenSq = ux * ux + uy * uy
        if (lenSq <= 0f) return 0f
        val dx = point.x - block.topLeft.x
        val dy = point.y - block.topLeft.y
        return ((dx * ux + dy * uy) / lenSq).coerceIn(0f, 1f)
    }

    fun resolveCursor(
        point: Offset,
        blocks: List<ProjectedOcrBlock>,
    ): LightboxOcrCursorState? {
        if (blocks.isEmpty()) return null
        val exact = LightboxOcrGeometry.hitTestBlock(point, blocks, touchPaddingPx = 0f)
        val blockIndex = if (exact != null) {
            blocks.indexOfFirst { it.id == exact.id }
        } else {
            nearestBlockIndex(point, blocks)
        }
        if (blockIndex < 0) return null
        val block = blocks[blockIndex]
        val charIdx = charIndexForFraction(block.text, alongFraction(point, block))
        return LightboxOcrCursorState(blockIndex = blockIndex, charIndex = charIdx)
    }

    fun coerceNonEmptyRange(
        anchor: LightboxOcrCursorState,
        moving: LightboxOcrCursorState,
        blocks: List<ProjectedOcrBlock>,
    ): LightboxOcrSelectionRangeState? {
        if (blocks.isEmpty()) return null
        if (anchor != moving) {
            return LightboxOcrSelectionRangeState.ordered(anchor, moving)
        }
        val block = blocks.getOrNull(moving.blockIndex) ?: return null
        if (block.text.isEmpty()) return null
        val adjustedChar = when {
            moving.charIndex < block.text.length -> moving.charIndex + 1
            moving.charIndex > 0 -> moving.charIndex - 1
            else -> return null
        }
        return LightboxOcrSelectionRangeState.ordered(
            anchor,
            moving.copy(charIndex = adjustedChar),
        )
    }

    fun computeHandles(
        range: LightboxOcrSelectionRangeState?,
        blocks: List<ProjectedOcrBlock>,
        knobOffsetPx: Float,
    ): OcrSelectionHandles? {
        if (range == null || range.isEmpty || blocks.isEmpty()) return null
        val ordered = LightboxOcrSelectionRangeState.ordered(range.start, range.end)
        val startBlock = blocks.getOrNull(ordered.start.blockIndex) ?: return null
        val endBlock = blocks.getOrNull(ordered.end.blockIndex) ?: return null
        val startAnchor = anchorForCursor(OcrDragHandle.START, ordered.start.charIndex, startBlock, knobOffsetPx)
        val endAnchor = anchorForCursor(OcrDragHandle.END, ordered.end.charIndex, endBlock, knobOffsetPx)
        return OcrSelectionHandles(start = startAnchor, end = endAnchor)
    }

    fun hitTestHandle(
        point: Offset,
        handles: OcrSelectionHandles?,
        hitRadiusPx: Float,
    ): OcrDragHandle? {
        if (handles == null || hitRadiusPx <= 0f) return null
        val startDist = min(
            distance(point, handles.start.knobCenter),
            distance(point, handles.start.caretBottom),
        )
        val endDist = min(
            distance(point, handles.end.knobCenter),
            distance(point, handles.end.caretBottom),
        )
        val minDist = min(startDist, endDist)
        if (minDist > hitRadiusPx) return null
        return if (startDist <= endDist) OcrDragHandle.START else OcrDragHandle.END
    }

    private fun anchorForCursor(
        handle: OcrDragHandle,
        charIndex: Int,
        block: ProjectedOcrBlock,
        knobOffsetPx: Float,
    ): OcrHandleAnchor {
        val frac = fractionForCharIndex(block.text, charIndex)
        val u = block.topRight - block.topLeft
        val v = block.bottomLeft - block.topLeft
        val caretTop = block.topLeft + u * frac
        val caretBottom = caretTop + v
        val uHat = normalize(u)
        val vHat = normalize(v)
        val horizontalSign = if (handle == OcrDragHandle.START) -1f else 1f
        val knobCenter = caretBottom + vHat * knobOffsetPx + uHat * (knobOffsetPx * 0.72f * horizontalSign)
        return OcrHandleAnchor(
            handle = handle,
            caretTop = caretTop,
            caretBottom = caretBottom,
            knobCenter = knobCenter,
            angleDegrees = block.angleDegrees,
        )
    }

    private fun nearestBlockIndex(point: Offset, blocks: List<ProjectedOcrBlock>): Int {
        var bestIndex = -1
        var bestScore = Float.MAX_VALUE
        for (i in blocks.indices) {
            val box = blocks[i].boundingBox
            val dx = when {
                point.x < box.left -> box.left - point.x
                point.x > box.right -> point.x - box.right
                else -> 0f
            }
            val dy = when {
                point.y < box.top -> box.top - point.y
                point.y > box.bottom -> point.y - box.bottom
                else -> 0f
            }
            val score = hypot(dx, dy * 1.4f)
            if (score < bestScore) {
                bestScore = score
                bestIndex = i
            }
        }
        return bestIndex
    }

    private fun charWeight(ch: Char): Float = when {
        ch in NARROW_CHARS -> 0.48f
        ch in WIDE_CHARS -> 1.35f
        ch in 'A'..'Z' -> 1.12f
        else -> 1.0f
    }

    private fun normalize(offset: Offset): Offset {
        val len = hypot(offset.x, offset.y)
        return if (len > 0f) Offset(offset.x / len, offset.y / len) else Offset.Zero
    }

    private fun distance(a: Offset, b: Offset): Float = hypot(a.x - b.x, a.y - b.y)
}
