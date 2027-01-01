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

import androidx.compose.animation.core.SnapSpec
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrCursorState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrSelectionRangeState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomableState
import kotlin.math.abs
import kotlin.math.max

private const val MIN_PINCH_DELTA = 0.5f
private const val MAX_PINCH_DELTA = 2f
private const val ZOOM_EPSILON = 0.0005f

internal data class OcrTouchDimensions(
    val touchPaddingPx: Float,
    val knobRadiusPx: Float,
    val knobOffsetPx: Float,
    val handleHitRadiusPx: Float,
    val unselectedStrokePx: Float,
    val caretWidthPx: Float,
    val handleBorderPx: Float,
)

internal suspend fun AwaitPointerEventScope.handleOcrGesture(
    boundsProvider: () -> Rect,
    ocrProvider: () -> LightboxOcrState,
    rangeProvider: () -> LightboxOcrSelectionRangeState?,
    dims: OcrTouchDimensions,
    zoomableState: ZoomableState,
    scope: CoroutineScope,
    haptic: HapticFeedback,
    onSelectRange: (LightboxOcrSelectionRangeState?) -> Unit,
    onExitOverlay: () -> Unit,
) {
    val firstDown = awaitFirstDown(requireUnconsumed = false)
    val ocr = ocrProvider()
    val projected = LightboxOcrGeometry.projectBlocks(ocr.blocks, boundsProvider())
    val initialRange = rangeProvider()
    val handles = LightboxOcrTextMetrics.computeHandles(initialRange, projected, dims.knobOffsetPx)
    val grabbedHandle = LightboxOcrTextMetrics.hitTestHandle(firstDown.position, handles, dims.handleHitRadiusPx)

    if (grabbedHandle != null && initialRange != null && handles != null) {
        firstDown.consume()
        trackHandleDrag(
            grabbedHandle = grabbedHandle,
            initialRange = initialRange,
            handles = handles,
            downPosition = firstDown.position,
            projected = projected,
            haptic = haptic,
            onSelectRange = onSelectRange,
        )
        return
    }

    trackSelectionOrZoomGesture(
        firstDown = firstDown,
        ocr = ocr,
        initialRange = initialRange,
        projected = projected,
        dims = dims,
        zoomableState = zoomableState,
        scope = scope,
        haptic = haptic,
        onSelectRange = onSelectRange,
        onExitOverlay = onExitOverlay,
    )
}

private suspend fun AwaitPointerEventScope.trackHandleDrag(
    grabbedHandle: OcrDragHandle,
    initialRange: LightboxOcrSelectionRangeState,
    handles: OcrSelectionHandles,
    downPosition: Offset,
    projected: List<ProjectedOcrBlock>,
    haptic: HapticFeedback,
    onSelectRange: (LightboxOcrSelectionRangeState?) -> Unit,
) {
    val ordered = LightboxOcrSelectionRangeState.ordered(initialRange.start, initialRange.end)
    val anchor = if (grabbedHandle == OcrDragHandle.START) ordered.end else ordered.start
    val grabbedAnchor = if (grabbedHandle == OcrDragHandle.START) handles.start else handles.end
    val grabOffset = grabbedAnchor.caretMidpoint - downPosition
    var lastRange = ordered

    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter(PointerInputChange::pressed)
        if (pressed.isEmpty()) break
        val change = pressed.first()
        val cursor = LightboxOcrTextMetrics.resolveCursor(change.position + grabOffset, projected)
        val updated = cursor?.let { LightboxOcrTextMetrics.coerceNonEmptyRange(anchor, it, projected) }
        if (updated != null && updated != lastRange) {
            lastRange = updated
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelectRange(updated)
        }
        event.changes.forEach(PointerInputChange::consume)
    }
}

private suspend fun AwaitPointerEventScope.trackSelectionOrZoomGesture(
    firstDown: PointerInputChange,
    ocr: LightboxOcrState,
    initialRange: LightboxOcrSelectionRangeState?,
    projected: List<ProjectedOcrBlock>,
    dims: OcrTouchDimensions,
    zoomableState: ZoomableState,
    scope: CoroutineScope,
    haptic: HapticFeedback,
    onSelectRange: (LightboxOcrSelectionRangeState?) -> Unit,
    onExitOverlay: () -> Unit,
) {
    val touchSlop = viewConfiguration.touchSlop
    val multiTouch = MultiTouchAccumulator(zoomableState, scope)
    var isMultiTouch = false
    var isDragging = false
    var dragAnchor: LightboxOcrCursorState? = null
    var lastEmitted: LightboxOcrSelectionRangeState? = null

    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter(PointerInputChange::pressed)
        if (pressed.size >= 2) {
            isMultiTouch = true
            multiTouch.submit(event)
            event.changes.forEach(PointerInputChange::consume)
        } else if (pressed.size == 1 && !isMultiTouch) {
            val change = pressed.first()
            if (!isDragging && (change.position - firstDown.position).getDistance() > touchSlop) {
                isDragging = true
                dragAnchor = LightboxOcrTextMetrics.resolveCursor(firstDown.position, projected)
            }
            if (isDragging && dragAnchor != null) {
                val moving = LightboxOcrTextMetrics.resolveCursor(change.position, projected)
                val updated = moving?.let { LightboxOcrTextMetrics.coerceNonEmptyRange(dragAnchor, it, projected) }
                if (updated != null && updated != lastEmitted) {
                    lastEmitted = updated
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectRange(updated)
                }
            }
            change.consume()
        }
        if (pressed.isEmpty()) break
    }

    if (!isMultiTouch && !isDragging) {
        handleOcrTap(firstDown.position, ocr, initialRange, projected, dims.touchPaddingPx, haptic, onSelectRange, onExitOverlay)
    }
}

private class MultiTouchAccumulator(
    private val zoomableState: ZoomableState,
    private val scope: CoroutineScope,
) {
    private var pendingZoom = 1f
    private var pendingPan = Offset.Zero
    private var latestCentroid = Offset.Unspecified
    private var drainJob: Job? = null

    fun submit(event: PointerEvent) {
        val zoomChange = event.calculateZoom()
        if (zoomChange.isFinite() && zoomChange > 0f) {
            pendingZoom = (pendingZoom * zoomChange).coerceIn(MIN_PINCH_DELTA, MAX_PINCH_DELTA)
        }
        val panChange = event.calculatePan()
        if (panChange.isFinite) {
            pendingPan += panChange
        }
        val centroid = event.calculateCentroid(useCurrent = true)
        if (centroid.isSpecified && centroid.isFinite) {
            latestCentroid = centroid
        }
        scheduleDrain()
    }

    private fun scheduleDrain() {
        if (drainJob?.isActive == true) return
        drainJob = scope.launch {
            while (hasPending()) {
                val zoom = pendingZoom
                val pan = pendingPan
                val centroid = latestCentroid
                pendingZoom = 1f
                pendingPan = Offset.Zero
                applyMultiTouchTransform(zoomableState, zoom, pan, centroid)
            }
        }
    }

    private fun hasPending(): Boolean =
        abs(pendingZoom - 1f) > ZOOM_EPSILON || pendingPan != Offset.Zero
}

internal suspend fun applyMultiTouchTransform(
    zoomableState: ZoomableState,
    zoomChange: Float,
    panChange: Offset,
    centroid: Offset,
) {
    val targetZoom = computeSafeTargetZoom(zoomableState, zoomChange)
    if (targetZoom != null && centroid.isSpecified && centroid.isFinite) {
        zoomableState.zoomTo(targetZoom, centroid, SnapSpec())
    }
    if (panChange != Offset.Zero && panChange.isFinite) {
        zoomableState.panBy(panChange, SnapSpec())
    }
}

internal fun computeSafeTargetZoom(
    zoomableState: ZoomableState,
    zoomChange: Float,
): Float? {
    if (!zoomChange.isFinite() || zoomChange <= 0f || zoomChange == 1f) return null
    val transformation = zoomableState.contentTransformation
    if (!transformation.isSpecified) return null
    val currentScale = max(transformation.scale.scaleX, transformation.scale.scaleY)
    val initialScale = max(
        transformation.scaleMetadata.initialScale.scaleX,
        transformation.scaleMetadata.initialScale.scaleY,
    )
    if (!currentScale.isFinite() || currentScale <= 0f) return null
    if (!initialScale.isFinite() || initialScale <= 0f) return null
    val minZoom = initialScale * zoomableState.zoomSpec.minimum.factor
    val maxZoom = max(minZoom, zoomableState.zoomSpec.maximum.factor)
    val target = (currentScale * zoomChange.coerceIn(MIN_PINCH_DELTA, MAX_PINCH_DELTA))
        .coerceIn(minZoom, maxZoom)
    return target.takeIf { it.isFinite() && it > 0f && abs(it - currentScale) > ZOOM_EPSILON }
}

private fun handleOcrTap(
    position: Offset,
    ocr: LightboxOcrState,
    currentRange: LightboxOcrSelectionRangeState?,
    projected: List<ProjectedOcrBlock>,
    touchPaddingPx: Float,
    haptic: HapticFeedback,
    onSelectRange: (LightboxOcrSelectionRangeState?) -> Unit,
    onExitOverlay: () -> Unit,
) {
    val hit = LightboxOcrGeometry.hitTestBlock(position, projected, touchPaddingPx)
    if (hit != null) {
        val blockIndex = projected.indexOfFirst { it.id == hit.id }
        val blockRange = ocr.blockSelectionRange(blockIndex)
        if (blockRange != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelectRange(blockRange)
            return
        }
    }
    if (currentRange != null) {
        onSelectRange(null)
    } else {
        onExitOverlay()
    }
}
