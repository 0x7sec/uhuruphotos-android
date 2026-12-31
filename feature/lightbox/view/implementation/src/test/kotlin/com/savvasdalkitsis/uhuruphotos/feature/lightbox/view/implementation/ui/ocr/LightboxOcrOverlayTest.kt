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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrBlockState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrCursorState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrPointState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrSelectionRangeState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrState
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.ContentTheme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.Theme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeContrast
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeMode
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    private var knobOffsetPx = 0f
    private var currentRange by mutableStateOf<LightboxOcrSelectionRangeState?>(null)

    private val ocr = LightboxOcrState(
        fullText = "Hello World\nSecond Line",
        blocks = persistentListOf(
            LightboxOcrBlockState(
                id = 0,
                text = "Hello World",
                topLeft = LightboxOcrPointState(0.1f, 0.2f),
                topRight = LightboxOcrPointState(0.9f, 0.2f),
                bottomRight = LightboxOcrPointState(0.9f, 0.32f),
                bottomLeft = LightboxOcrPointState(0.1f, 0.32f),
            ),
            LightboxOcrBlockState(
                id = 1,
                text = "Second Line",
                topLeft = LightboxOcrPointState(0.1f, 0.50f),
                topRight = LightboxOcrPointState(0.9f, 0.50f),
                bottomRight = LightboxOcrPointState(0.9f, 0.62f),
                bottomLeft = LightboxOcrPointState(0.1f, 0.62f),
            ),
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
        initialRange: LightboxOcrSelectionRangeState? = null,
        onExitOverlay: () -> Unit = {},
    ) {
        currentRange = initialRange
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                val density = LocalDensity.current
                val boxSize = 300.dp
                canvasPx = with(density) { boxSize.toPx() }
                knobOffsetPx = with(density) { 13.dp.toPx() }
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
                            ocr = ocr,
                            selectionRange = currentRange,
                            zoomableState = zoomableState,
                            onSelectRange = { currentRange = it },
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
    fun `tapping a block selects it, shows live preview, and tapping empty clears then exits`() {
        var exited = false
        render(onExitOverlay = { exited = true })

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            click(Offset(canvasPx * 0.5f, canvasPx * 0.26f))
        }
        composeRule.waitForIdle()

        assertEquals("Hello World", ocr.selectedSubstringOrNull(currentRange))
        composeRule.onNodeWithTag(OCR_SELECTION_PREVIEW_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Hello World").assertIsDisplayed()

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            click(Offset(canvasPx * 0.5f, canvasPx * 0.88f))
        }
        composeRule.waitForIdle()
        assertNull(currentRange)

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            click(Offset(canvasPx * 0.5f, canvasPx * 0.88f))
        }
        assertTrue(exited)
    }

    @Test
    fun `dragging both start and end cursor handles trims selection inside a block`() {
        val fullFirst = LightboxOcrSelectionRangeState(
            start = LightboxOcrCursorState(0, 0),
            end = LightboxOcrCursorState(0, "Hello World".length),
        )
        render(initialRange = fullFirst)

        val bounds = LightboxOcrGeometry.imageViewportBounds(hostZoomableState)
        val projected = LightboxOcrGeometry.projectBlocks(ocr.blocks, bounds)
        val handles = LightboxOcrTextMetrics.computeHandles(currentRange, projected, knobOffsetPx)!!

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            swipe(
                start = handles.start.knobCenter,
                end = Offset(handles.start.knobCenter.x + canvasPx * 0.42f, handles.start.knobCenter.y),
                durationMillis = 120,
            )
        }
        composeRule.waitForIdle()

        val afterStartDrag = currentRange
        assertNotNull(afterStartDrag)
        assertTrue(afterStartDrag!!.start.charIndex > 0)
        assertEquals("Hello World".length, afterStartDrag.end.charIndex)

        val updatedHandles = LightboxOcrTextMetrics.computeHandles(currentRange, projected, knobOffsetPx)!!
        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            swipe(
                start = updatedHandles.end.knobCenter,
                end = Offset(updatedHandles.end.knobCenter.x - canvasPx * 0.25f, updatedHandles.end.knobCenter.y),
                durationMillis = 120,
            )
        }
        composeRule.waitForIdle()

        val afterEndDrag = currentRange
        assertNotNull(afterEndDrag)
        assertTrue(afterEndDrag!!.end.charIndex < "Hello World".length)
        assertTrue(ocr.selectedSubstringOrNull(afterEndDrag)!!.length < "Hello World".length)
    }

    @Test
    fun `dragging end handle across blocks extends selection onto second line`() {
        val fullFirst = LightboxOcrSelectionRangeState(
            start = LightboxOcrCursorState(0, 0),
            end = LightboxOcrCursorState(0, "Hello World".length),
        )
        render(initialRange = fullFirst)

        val bounds = LightboxOcrGeometry.imageViewportBounds(hostZoomableState)
        val projected = LightboxOcrGeometry.projectBlocks(ocr.blocks, bounds)
        val handles = LightboxOcrTextMetrics.computeHandles(currentRange, projected, knobOffsetPx)!!

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            swipe(
                start = handles.end.knobCenter,
                end = Offset(canvasPx * 0.55f, canvasPx * 0.56f),
                durationMillis = 120,
            )
        }
        composeRule.waitForIdle()

        val extended = currentRange
        assertNotNull(extended)
        assertEquals(0, extended!!.start.blockIndex)
        assertEquals(1, extended.end.blockIndex)
        assertTrue(ocr.selectedSubstringOrNull(extended)!!.contains('\n'))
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
