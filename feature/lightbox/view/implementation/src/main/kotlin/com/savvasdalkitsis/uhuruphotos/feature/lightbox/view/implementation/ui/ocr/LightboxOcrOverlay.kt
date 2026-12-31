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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrBlockState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomableState
import kotlin.math.min

private val ScrimColor = Color.Black.copy(alpha = 0.22f)
private val UnselectedFillColor = Color.White.copy(alpha = 0.20f)
private val UnselectedStrokeColor = Color.White.copy(alpha = 0.55f)

internal const val OCR_OVERLAY_TEST_TAG = "lightbox_ocr_overlay"

@Composable
internal fun LightboxOcrOverlay(
    visible: Boolean,
    blocks: ImmutableList<LightboxOcrBlockState>,
    selectedBlockIds: ImmutableSet<Int>,
    zoomableState: ZoomableState,
    onToggleBlock: (Int) -> Unit,
    onSelectBlocks: (Set<Int>) -> Unit,
    onExitOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = visible && blocks.isNotEmpty()
    AnimatedVisibility(
        visible = active,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = modifier.fillMaxSize(),
    ) {
        LightboxOcrOverlayCanvas(
            blocks = blocks,
            selectedBlockIds = selectedBlockIds,
            zoomableState = zoomableState,
            onToggleBlock = onToggleBlock,
            onSelectBlocks = onSelectBlocks,
            onExitOverlay = onExitOverlay,
        )
    }
}

@Composable
private fun LightboxOcrOverlayCanvas(
    blocks: ImmutableList<LightboxOcrBlockState>,
    selectedBlockIds: ImmutableSet<Int>,
    zoomableState: ZoomableState,
    onToggleBlock: (Int) -> Unit,
    onSelectBlocks: (Set<Int>) -> Unit,
    onExitOverlay: () -> Unit,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val touchPaddingPx = with(density) { 10.dp.toPx() }
    val unselectedStrokePx = with(density) { 1.dp.toPx() }
    val selectedStrokePx = with(density) { 2.dp.toPx() }

    val currentBlocks by rememberUpdatedState(blocks)
    val currentSelected by rememberUpdatedState(selectedBlockIds)
    val currentOnToggle by rememberUpdatedState(onToggleBlock)
    val currentOnSelect by rememberUpdatedState(onSelectBlocks)
    val currentOnExit by rememberUpdatedState(onExitOverlay)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag(OCR_OVERLAY_TEST_TAG)
            .pointerInput(zoomableState, touchPaddingPx) {
                awaitEachGesture {
                    handleOcrGesture(
                        boundsProvider = { LightboxOcrGeometry.imageViewportBounds(zoomableState) },
                        blocksProvider = { currentBlocks },
                        selectedProvider = { currentSelected },
                        touchPaddingPx = touchPaddingPx,
                        zoomableState = zoomableState,
                        scope = scope,
                        haptic = haptic,
                        onToggleBlock = { currentOnToggle(it) },
                        onSelectBlocks = { currentOnSelect(it) },
                        onExitOverlay = { currentOnExit() },
                    )
                }
            },
    ) {
        val bounds = LightboxOcrGeometry.imageViewportBounds(zoomableState)
        val projected = LightboxOcrGeometry.projectBlocks(blocks, bounds)
        drawRect(color = ScrimColor)
        for (block in projected) {
            drawOcrBlock(
                block = block,
                selected = block.id in selectedBlockIds,
                primaryColor = primaryColor,
                unselectedStrokePx = unselectedStrokePx,
                selectedStrokePx = selectedStrokePx,
            )
        }
    }
}

private fun DrawScope.drawOcrBlock(
    block: ProjectedOcrBlock,
    selected: Boolean,
    primaryColor: Color,
    unselectedStrokePx: Float,
    selectedStrokePx: Float,
) {
    val fillColor = if (selected) primaryColor.copy(alpha = 0.38f) else UnselectedFillColor
    val strokeColor = if (selected) primaryColor else UnselectedStrokeColor
    val strokeWidth = if (selected) selectedStrokePx else unselectedStrokePx
    val radius = min(block.height * 0.22f, 12f)
    val cornerRadius = CornerRadius(radius, radius)
    val rectSize = Size(block.width, block.height)
    rotate(degrees = block.angleDegrees, pivot = block.topLeft) {
        drawRoundRect(
            color = fillColor,
            topLeft = block.topLeft,
            size = rectSize,
            cornerRadius = cornerRadius,
        )
        drawRoundRect(
            color = strokeColor,
            topLeft = block.topLeft,
            size = rectSize,
            cornerRadius = cornerRadius,
            style = Stroke(width = strokeWidth),
        )
    }
}

private suspend fun AwaitPointerEventScope.handleOcrGesture(
    boundsProvider: () -> Rect,
    blocksProvider: () -> List<LightboxOcrBlockState>,
    selectedProvider: () -> Set<Int>,
    touchPaddingPx: Float,
    zoomableState: ZoomableState,
    scope: CoroutineScope,
    haptic: HapticFeedback,
    onToggleBlock: (Int) -> Unit,
    onSelectBlocks: (Set<Int>) -> Unit,
    onExitOverlay: () -> Unit,
) {
    val firstDown = awaitFirstDown(requireUnconsumed = false)
    val projected = LightboxOcrGeometry.projectBlocks(blocksProvider(), boundsProvider())
    val dragSelected = selectedProvider().toMutableSet()
    val touchSlop = viewConfiguration.touchSlop
    var isMultiTouch = false
    var isDragging = false
    var lastPosition = firstDown.position

    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter(PointerInputChange::pressed)
        if (pressed.size >= 2) {
            isMultiTouch = true
            forwardMultiTouchToZoomable(event, zoomableState, scope)
            event.changes.forEach(PointerInputChange::consume)
        } else if (pressed.size == 1 && !isMultiTouch) {
            val change = pressed.first()
            val moved = (change.position - firstDown.position).getDistance()
            if (!isDragging && moved > touchSlop) {
                isDragging = true
                applySweepSelection(firstDown.position, change.position, projected, touchPaddingPx, dragSelected, haptic, onSelectBlocks)
            } else if (isDragging) {
                applySweepSelection(lastPosition, change.position, projected, touchPaddingPx, dragSelected, haptic, onSelectBlocks)
            }
            lastPosition = change.position
            change.consume()
        }
        if (pressed.isEmpty()) break
    }

    if (!isMultiTouch && !isDragging) {
        handleOcrTap(
            position = firstDown.position,
            projected = projected,
            selected = selectedProvider(),
            touchPaddingPx = touchPaddingPx,
            haptic = haptic,
            onToggleBlock = onToggleBlock,
            onSelectBlocks = onSelectBlocks,
            onExitOverlay = onExitOverlay,
        )
    }
}

private fun forwardMultiTouchToZoomable(
    event: PointerEvent,
    zoomableState: ZoomableState,
    scope: CoroutineScope,
) {
    val zoomChange = event.calculateZoom()
    val panChange = event.calculatePan()
    val centroid = event.calculateCentroid(useCurrent = true)
    scope.launch {
        if (zoomChange != 1f && centroid != Offset.Unspecified) {
            zoomableState.zoomBy(zoomChange, centroid, SnapSpec())
        }
        if (panChange != Offset.Zero) {
            zoomableState.panBy(panChange, SnapSpec())
        }
    }
}

private fun applySweepSelection(
    start: Offset,
    end: Offset,
    projected: List<ProjectedOcrBlock>,
    touchPaddingPx: Float,
    dragSelected: MutableSet<Int>,
    haptic: HapticFeedback,
    onSelectBlocks: (Set<Int>) -> Unit,
) {
    val hits = LightboxOcrGeometry.blocksHitBySegment(start, end, projected, touchPaddingPx)
    if (dragSelected.addAll(hits)) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelectBlocks(dragSelected.toSet())
    }
}

private fun handleOcrTap(
    position: Offset,
    projected: List<ProjectedOcrBlock>,
    selected: Set<Int>,
    touchPaddingPx: Float,
    haptic: HapticFeedback,
    onToggleBlock: (Int) -> Unit,
    onSelectBlocks: (Set<Int>) -> Unit,
    onExitOverlay: () -> Unit,
) {
    val hit = LightboxOcrGeometry.hitTestBlock(position, projected, touchPaddingPx)
    when {
        hit != null -> {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onToggleBlock(hit.id)
        }
        selected.isNotEmpty() -> onSelectBlocks(emptySet())
        else -> onExitOverlay()
    }
}
