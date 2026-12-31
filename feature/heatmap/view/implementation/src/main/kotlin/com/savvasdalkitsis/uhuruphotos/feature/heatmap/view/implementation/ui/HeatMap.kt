/*
Copyright 2022 Savvas Dalkitsis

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
@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.savvasdalkitsis.uhuruphotos.feature.heatmap.view.implementation.ui

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import com.savvasdalkitsis.uhuruphotos.feature.heatmap.view.implementation.seam.actions.HeatMapAction
import com.savvasdalkitsis.uhuruphotos.feature.heatmap.view.implementation.ui.state.HeatMapState
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.MapViewportFitter
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.ui.MapViewState
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.ui.rememberMapViewState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun SharedTransitionScope.HeatMap(
    state: HeatMapState,
    action: (HeatMapAction) -> Unit
) {
    val locationPermissionState = rememberPermissionState(
        android.Manifest.permission.ACCESS_FINE_LOCATION
    )
    val isLandscape = LocalConfiguration.current.orientation == ORIENTATION_LANDSCAPE
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (state.initialViewport != null) {
            val mapWidthDp = if (isLandscape) maxWidth.value * 0.5f else maxWidth.value
            val mapHeightDp = if (isLandscape) maxHeight.value else (maxHeight.value - 308f).coerceAtLeast(180f)
            val mapViewState: MapViewState = rememberMapViewState(
                initialPosition = state.initialViewport.center,
                initialZoom = state.initialViewport.zoom,
            )
            var fittedToPoints by remember(mapViewState) { mutableStateOf(false) }
            LaunchedEffect(mapViewState, state.allPoints, mapWidthDp, mapHeightDp) {
                if (!fittedToPoints && state.allPoints.isNotEmpty()) {
                    val fitted = MapViewportFitter.fitViewport(
                        points = state.allPoints,
                        widthDp = mapWidthDp.coerceAtLeast(180f),
                        heightDp = mapHeightDp.coerceAtLeast(180f),
                    )
                    if (fitted != null) {
                        fittedToPoints = true
                        mapViewState.moveToViewport(fitted)
                    }
                }
            }
            when {
                isLandscape -> SidePanelHeatMap(
                    state,
                    action,
                    locationPermissionState,
                    mapViewState
                )

                else -> BottomPanelHeatMap(state, action, locationPermissionState, mapViewState)
            }
        }
    }

    LaunchedEffect(locationPermissionState.status) {
        if (!locationPermissionState.status.isGranted
            && !locationPermissionState.status.shouldShowRationale
        ) {
            locationPermissionState.launchPermissionRequest()
        }
    }
}
