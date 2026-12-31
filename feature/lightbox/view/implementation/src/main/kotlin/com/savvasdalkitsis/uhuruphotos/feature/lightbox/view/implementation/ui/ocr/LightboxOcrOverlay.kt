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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrSelectionRangeState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrState
import me.saket.telephoto.zoomable.ZoomableState

private val ScrimColor = Color.Black.copy(alpha = 0.22f)

internal const val OCR_OVERLAY_TEST_TAG = "lightbox_ocr_overlay"

@Composable
internal fun LightboxOcrOverlay(
    visible: Boolean,
    ocr: LightboxOcrState?,
    selectionRange: LightboxOcrSelectionRangeState?,
    zoomableState: ZoomableState,
    onSelectRange: (LightboxOcrSelectionRangeState?) -> Unit,
    onExitOverlay: () -> Unit,
    topInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val active = visible && ocr != null && ocr.hasBlocks
    AnimatedVisibility(
        visible = active,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(140)),
        modifier = modifier.fillMaxSize(),
    ) {
        if (ocr != null) {
            val selectedPreview = remember(ocr, selectionRange) {
                ocr.selectedSubstringOrNull(selectionRange)
            }
            Box(modifier = Modifier.fillMaxSize()) {
                LightboxOcrOverlayCanvas(
                    ocr = ocr,
                    selectionRange = selectionRange,
                    zoomableState = zoomableState,
                    onSelectRange = onSelectRange,
                    onExitOverlay = onExitOverlay,
                )
                LightboxOcrSelectionPreview(
                    selectedText = selectedPreview,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topInset + 8.dp, start = 16.dp, end = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun LightboxOcrOverlayCanvas(
    ocr: LightboxOcrState,
    selectionRange: LightboxOcrSelectionRangeState?,
    zoomableState: ZoomableState,
    onSelectRange: (LightboxOcrSelectionRangeState?) -> Unit,
    onExitOverlay: () -> Unit,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dims = rememberOcrTouchDimensions()

    val currentOcr by rememberUpdatedState(ocr)
    val currentRange by rememberUpdatedState(selectionRange)
    val currentOnSelectRange by rememberUpdatedState(onSelectRange)
    val currentOnExit by rememberUpdatedState(onExitOverlay)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag(OCR_OVERLAY_TEST_TAG)
            .pointerInput(zoomableState, dims) {
                awaitEachGesture {
                    handleOcrGesture(
                        boundsProvider = { LightboxOcrGeometry.imageViewportBounds(zoomableState) },
                        ocrProvider = { currentOcr },
                        rangeProvider = { currentRange },
                        dims = dims,
                        zoomableState = zoomableState,
                        scope = scope,
                        haptic = haptic,
                        onSelectRange = { currentOnSelectRange(it) },
                        onExitOverlay = { currentOnExit() },
                    )
                }
            },
    ) {
        val bounds = LightboxOcrGeometry.imageViewportBounds(zoomableState)
        val projected = LightboxOcrGeometry.projectBlocks(ocr.blocks, bounds)
        val handles = LightboxOcrTextMetrics.computeHandles(selectionRange, projected, dims.knobOffsetPx)
        drawRect(color = ScrimColor)
        drawOcrBlocksWithSelection(projected, selectionRange, primaryColor, dims.unselectedStrokePx)
        drawOcrSelectionHandles(handles, primaryColor, dims.knobRadiusPx, dims.caretWidthPx, dims.handleBorderPx)
    }
}

@Composable
private fun rememberOcrTouchDimensions(): OcrTouchDimensions {
    val density = LocalDensity.current
    return remember(density) {
        with(density) {
            OcrTouchDimensions(
                touchPaddingPx = 10.dp.toPx(),
                knobRadiusPx = 11.dp.toPx(),
                knobOffsetPx = 13.dp.toPx(),
                handleHitRadiusPx = 28.dp.toPx(),
                unselectedStrokePx = 1.dp.toPx(),
                caretWidthPx = 2.5.dp.toPx(),
                handleBorderPx = 1.5.dp.toPx(),
            )
        }
    }
}
