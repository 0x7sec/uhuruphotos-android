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

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrSelectionRangeState
import kotlin.math.min

private val UnselectedFillColor = Color.White.copy(alpha = 0.20f)
private val UnselectedStrokeColor = Color.White.copy(alpha = 0.55f)

internal fun DrawScope.drawOcrBlocksWithSelection(
    blocks: List<ProjectedOcrBlock>,
    range: LightboxOcrSelectionRangeState?,
    primaryColor: Color,
    unselectedStrokePx: Float,
) {
    val ordered = range?.takeUnless { it.isEmpty }?.let {
        LightboxOcrSelectionRangeState.ordered(it.start, it.end)
    }
    for (index in blocks.indices) {
        val block = blocks[index]
        drawBlockBackdrop(block, unselectedStrokePx)
        if (ordered != null && index in ordered.start.blockIndex..ordered.end.blockIndex) {
            val localStart = if (index == ordered.start.blockIndex) ordered.start.charIndex else 0
            val localEnd = if (index == ordered.end.blockIndex) ordered.end.charIndex else block.text.length
            drawBlockSelectionRange(block, localStart, localEnd, primaryColor)
        }
    }
}

internal fun DrawScope.drawOcrSelectionHandles(
    handles: OcrSelectionHandles?,
    primaryColor: Color,
    knobRadiusPx: Float,
    caretWidthPx: Float,
    borderWidthPx: Float,
) {
    if (handles == null) return
    drawSingleHandle(handles.start, primaryColor, knobRadiusPx, caretWidthPx, borderWidthPx)
    drawSingleHandle(handles.end, primaryColor, knobRadiusPx, caretWidthPx, borderWidthPx)
}

private fun DrawScope.drawBlockBackdrop(
    block: ProjectedOcrBlock,
    strokePx: Float,
) {
    val radius = min(block.height * 0.22f, 12f)
    val cornerRadius = CornerRadius(radius, radius)
    val rectSize = Size(block.width, block.height)
    rotate(degrees = block.angleDegrees, pivot = block.topLeft) {
        drawRoundRect(
            color = UnselectedFillColor,
            topLeft = block.topLeft,
            size = rectSize,
            cornerRadius = cornerRadius,
        )
        drawRoundRect(
            color = UnselectedStrokeColor,
            topLeft = block.topLeft,
            size = rectSize,
            cornerRadius = cornerRadius,
            style = Stroke(width = strokePx),
        )
    }
}

private fun DrawScope.drawBlockSelectionRange(
    block: ProjectedOcrBlock,
    startChar: Int,
    endChar: Int,
    primaryColor: Color,
) {
    if (endChar <= startChar) return
    val startFrac = LightboxOcrTextMetrics.fractionForCharIndex(block.text, startChar)
    val endFrac = LightboxOcrTextMetrics.fractionForCharIndex(block.text, endChar)
    val selectionWidth = (endFrac - startFrac) * block.width
    if (selectionWidth <= 0f) return
    val radius = min(block.height * 0.16f, 8f)
    val cornerRadius = CornerRadius(radius, radius)
    rotate(degrees = block.angleDegrees, pivot = block.topLeft) {
        drawRoundRect(
            color = primaryColor.copy(alpha = 0.42f),
            topLeft = Offset(block.topLeft.x + startFrac * block.width, block.topLeft.y),
            size = Size(selectionWidth, block.height),
            cornerRadius = cornerRadius,
        )
    }
}

private fun DrawScope.drawSingleHandle(
    anchor: OcrHandleAnchor,
    primaryColor: Color,
    knobRadiusPx: Float,
    caretWidthPx: Float,
    borderWidthPx: Float,
) {
    drawLine(
        color = Color.White,
        start = anchor.caretTop,
        end = anchor.caretBottom,
        strokeWidth = caretWidthPx + borderWidthPx,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = primaryColor,
        start = anchor.caretTop,
        end = anchor.caretBottom,
        strokeWidth = caretWidthPx,
        cap = StrokeCap.Round,
    )
    val teardrop = buildTeardropPath(anchor, knobRadiusPx)
    drawPath(path = teardrop, color = primaryColor)
    drawPath(
        path = teardrop,
        color = Color.White,
        style = Stroke(width = borderWidthPx),
    )
}

private fun buildTeardropPath(anchor: OcrHandleAnchor, radius: Float): Path {
    val tip = anchor.caretBottom
    val center = anchor.knobCenter
    val rect = Rect(
        left = center.x - radius,
        top = center.y - radius,
        right = center.x + radius,
        bottom = center.y + radius,
    )
    val baseAngle = if (anchor.handle == OcrDragHandle.START) 0f else 180f
    val startAngle = baseAngle + anchor.angleDegrees
    val sweepAngle = if (anchor.handle == OcrDragHandle.START) 270f else -270f
    return Path().apply {
        moveTo(tip.x, tip.y)
        arcTo(
            rect = rect,
            startAngleDegrees = startAngle,
            sweepAngleDegrees = sweepAngle,
            forceMoveTo = false,
        )
        close()
    }
}
