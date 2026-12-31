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

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.SnapSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrBlockState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrPointState
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.ContentTheme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.Theme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeContrast
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeMode
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LightboxOcrOverlayTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<ComponentActivity>
    private lateinit var hostZoomableState: ZoomableState
    private lateinit var hostScope: CoroutineScope
    private var canvasPx = 0f

    private val blocks = persistentListOf(
        LightboxOcrBlockState(
            id = 0,
            text = "Top line",
            topLeft = LightboxOcrPointState(0.1f, 0.1f),
            topRight = LightboxOcrPointState(0.9f, 0.1f),
            bottomRight = LightboxOcrPointState(0.9f, 0.25f),
            bottomLeft = LightboxOcrPointState(0.1f, 0.25f),
        ),
        LightboxOcrBlockState(
            id = 1,
            text = "Middle line",
            topLeft = LightboxOcrPointState(0.1f, 0.35f),
            topRight = LightboxOcrPointState(0.9f, 0.35f),
            bottomRight = LightboxOcrPointState(0.9f, 0.50f),
            bottomLeft = LightboxOcrPointState(0.1f, 0.50f),
        ),
    )

    @Before
    fun registerHostActivity() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(application.packageManager)
            .addActivityIfNotPresent(ComponentName(application, ComponentActivity::class.java))
    }

    @After
    fun closeHostActivity() {
        if (::scenario.isInitialized) {
            scenario.close()
        }
    }

    private fun render(
        visible: Boolean = true,
        selectedIds: ImmutableSet<Int> = persistentSetOf(),
        onToggleBlock: (Int) -> Unit = {},
        onSelectBlocks: (Set<Int>) -> Unit = {},
        onExitOverlay: () -> Unit = {},
    ) {
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                val density = LocalDensity.current
                val boxSize = 300.dp
                canvasPx = with(density) { boxSize.toPx() }
                val zoomableState = rememberZoomableState()
                hostZoomableState = zoomableState
                hostScope = rememberCoroutineScope()
                ContentTheme(ThemeMode.default, ThemeContrast.default, Theme.default) {
                    Box(Modifier.size(boxSize)) {
                        Box(Modifier.size(boxSize).zoomable(zoomableState))
                        LaunchedEffect(canvasPx) {
                            zoomableState.setContentLocation(
                                ZoomableContentLocation.unscaledAndTopLeftAligned(Size(canvasPx, canvasPx))
                            )
                        }
                        LightboxOcrOverlay(
                            visible = visible,
                            blocks = blocks,
                            selectedBlockIds = selectedIds,
                            zoomableState = zoomableState,
                            onToggleBlock = onToggleBlock,
                            onSelectBlocks = onSelectBlocks,
                            onExitOverlay = onExitOverlay,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `hides overlay when inactive`() {
        render(visible = false)
        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `tapping a block toggles its selection and tapping empty exits or clears`() {
        val toggled = mutableListOf<Int>()
        val selectedSnapshots = mutableListOf<Set<Int>>()
        var exited = false

        render(
            selectedIds = persistentSetOf(),
            onToggleBlock = toggled::add,
            onSelectBlocks = selectedSnapshots::add,
            onExitOverlay = { exited = true },
        )

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            click(Offset(canvasPx * 0.5f, canvasPx * 0.17f))
        }
        assertEquals(listOf(0), toggled)

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            click(Offset(canvasPx * 0.5f, canvasPx * 0.85f))
        }
        assertTrue(exited)
        scenario.close()

        render(
            selectedIds = persistentSetOf(0),
            onSelectBlocks = selectedSnapshots::add,
        )
        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            click(Offset(canvasPx * 0.5f, canvasPx * 0.85f))
        }
        assertEquals(listOf(emptySet<Int>()), selectedSnapshots)
    }

    @Test
    fun `dragging across multiple blocks selects them all`() {
        var latestSelection: Set<Int> = emptySet()

        render(
            selectedIds = persistentSetOf(),
            onSelectBlocks = { latestSelection = it },
        )

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            swipe(
                start = Offset(canvasPx * 0.5f, canvasPx * 0.15f),
                end = Offset(canvasPx * 0.5f, canvasPx * 0.45f),
                durationMillis = 150,
            )
        }

        assertEquals(setOf(0, 1), latestSelection)
    }

    @Test
    fun `keeps projected bounds unclipped when image is zoomed in`() {
        render()
        hostScope.launch {
            hostZoomableState.zoomTo(zoomFactor = 2f, animationSpec = SnapSpec())
        }
        composeRule.waitForIdle()

        val bounds = LightboxOcrGeometry.imageViewportBounds(hostZoomableState)

        assertEquals(canvasPx * 2f, bounds.width, 2f)
        assertEquals(canvasPx * 2f, bounds.height, 2f)
    }
}
