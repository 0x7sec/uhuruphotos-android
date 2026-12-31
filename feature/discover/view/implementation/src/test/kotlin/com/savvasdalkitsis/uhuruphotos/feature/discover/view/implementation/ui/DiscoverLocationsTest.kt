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
@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createComposeRule
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.DiscoverState
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.LatLon
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.LocalMapProvider
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.LocalMapViewFactoryProvider
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.LocalMapViewStateFactory
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.MapProvider
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.Viewport
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.ui.CompositeMapViewFactoryProvider
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.ui.CompositeMapViewStateFactory
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.ui.MapViewFactory
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.ui.MapViewFactoryProvider
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.ui.MapViewState
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.ui.MapViewStateFactory
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DiscoverLocationsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val lahore = LatLon(31.5204, 74.3587)
    private val createdViewports = mutableListOf<Viewport>()
    private val movedViewports = mutableListOf<Viewport>()
    private val plottedPoints = mutableListOf<List<LatLon>>()

    @Test
    fun `waits for loaded viewport and plots photo points in the preview map`() {
        var state by mutableStateOf(DiscoverState())

        composeRule.setContent {
            ComposeResourcesContext()
            CompositionLocalProvider(
                LocalMapProvider provides MapProvider.MapLibre,
                LocalMapViewStateFactory provides CompositeMapViewStateFactory(setOf(factory)),
                LocalMapViewFactoryProvider provides CompositeMapViewFactoryProvider(setOf(viewFactory)),
            ) {
                SharedTransitionLayout {
                    DiscoverLocations(state)
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(emptyList<Viewport>(), createdViewports)

        state = state.copy(
            mapViewport = Viewport(lahore, 3f),
            mapPoints = persistentListOf(lahore),
        )
        composeRule.waitForIdle()

        assertEquals(listOf(Viewport(lahore, 10f)), createdViewports)
        assertEquals(listOf(Viewport(lahore, 10f)), movedViewports)
        assertEquals(listOf(listOf(lahore)), plottedPoints)
    }

    @OptIn(ExperimentalResourceApi::class)
    @Composable
    private fun ComposeResourcesContext() {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            PreviewContextConfigurationEffect()
        }
    }

    private val factory = MapViewStateFactory { _, initialPosition, initialZoom ->
        createdViewports += Viewport(initialPosition, initialZoom)
        FakeMapViewState(initialPosition, initialZoom)
    }

    private val viewFactory = MapViewFactoryProvider {
        MapViewFactory { _, mapViewState, _, _, _, content ->
            content?.invoke(mapViewState)
        }
    }

    private inner class FakeMapViewState(
        override val initialPosition: LatLon,
        override val initialZoom: Float,
    ) : MapViewState {
        override fun contains(latLon: LatLon) = true

        override suspend fun centerToLocation(latLon: LatLon) {
            movedViewports += Viewport(latLon, initialZoom)
        }

        override suspend fun moveToViewport(viewport: Viewport) {
            movedViewports += viewport
        }

        @Composable
        override fun Composition(onStoppedMoving: (Viewport) -> Unit) = Unit

        @Composable
        override fun Marker(latLon: LatLon) = Unit

        @Composable
        override fun HeatMap(allPoints: Collection<LatLon>, pointsOnVisibleMap: Collection<LatLon>) {
            plottedPoints += pointsOnVisibleMap.toList()
        }
    }
}
