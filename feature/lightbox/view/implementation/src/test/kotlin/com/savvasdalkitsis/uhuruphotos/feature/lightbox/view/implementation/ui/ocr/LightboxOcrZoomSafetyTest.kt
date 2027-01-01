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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrBlockState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrPointState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrSelectionRangeState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrState
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.ContentTheme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.Theme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeContrast
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeMode
import kotlinx.collections.immutable.persistentListOf
import me.saket.telephoto.zoomable.OverzoomEffect
import me.saket.telephoto.zoomable.ZoomLimit
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import org.junit.After
import org.junit.Assert.assertEquals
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
class LightboxOcrZoomSafetyTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<ComponentActivity>
    private lateinit var hostZoomableState: ZoomableState
    private var canvasPx = 0f
    private var currentRange by mutableStateOf<LightboxOcrSelectionRangeState?>(null)

    private val urduOcr = LightboxOcrState(
        fullText = "سلام دنیا\nنسخہ ڈاکٹر 2026",
        blocks = persistentListOf(
            LightboxOcrBlockState(
                id = 0,
                text = "سلام دنیا",
                topLeft = LightboxOcrPointState(0.15f, 0.2f),
                topRight = LightboxOcrPointState(0.85f, 0.2f),
                bottomRight = LightboxOcrPointState(0.85f, 0.32f),
                bottomLeft = LightboxOcrPointState(0.15f, 0.32f),
            ),
            LightboxOcrBlockState(
                id = 1,
                text = "نسخہ ڈاکٹر 2026",
                topLeft = LightboxOcrPointState(0.1f, 0.45f),
                topRight = LightboxOcrPointState(0.9f, 0.45f),
                bottomRight = LightboxOcrPointState(0.9f, 0.58f),
                bottomLeft = LightboxOcrPointState(0.1f, 0.58f),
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

    private fun renderHighResPhoto() {
        currentRange = null
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                val density = LocalDensity.current
                val boxSize = 300.dp
                canvasPx = with(density) { boxSize.toPx() }
                val zoomableState = rememberZoomableState(
                    zoomSpec = ZoomSpec(
                        maximum = ZoomLimit(factor = 3f, overzoomEffect = OverzoomEffect.RubberBanding),
                    ),
                )
                hostZoomableState = zoomableState
                ContentTheme(ThemeMode.default, ThemeContrast.default, Theme.default) {
                    Box(Modifier.size(boxSize)) {
                        Box(Modifier.size(boxSize).zoomable(zoomableState))
                        LaunchedEffect(canvasPx) {
                            zoomableState.setContentLocation(
                                ZoomableContentLocation.unscaledAndTopLeftAligned(Size(3000f, 4000f))
                            )
                        }
                        LightboxOcrOverlay(
                            visible = true,
                            ocr = urduOcr,
                            selectionRange = currentRange,
                            zoomableState = zoomableState,
                            onSelectRange = { currentRange = it },
                            onExitOverlay = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `pinching on a high resolution photo in OCR mode stays within safe zoom bounds`() {
        renderHighResPhoto()
        val initialScale = hostZoomableState.contentTransformation.scale.scaleX
        assertTrue(initialScale in 0.01f..0.5f)

        repeat(3) {
            composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
                pinch(
                    start0 = Offset(canvasPx * 0.45f, canvasPx * 0.5f),
                    end0 = Offset(canvasPx * 0.1f, canvasPx * 0.5f),
                    start1 = Offset(canvasPx * 0.55f, canvasPx * 0.5f),
                    end1 = Offset(canvasPx * 0.9f, canvasPx * 0.5f),
                    durationMillis = 120,
                )
            }
            composeRule.waitForIdle()
        }

        val afterZoomIn = hostZoomableState.contentTransformation
        assertTrue(afterZoomIn.scale.scaleX.isFinite())
        assertTrue(afterZoomIn.scale.scaleY.isFinite())
        assertTrue("Expected scaleX <= 3f but was ${afterZoomIn.scale.scaleX}", afterZoomIn.scale.scaleX <= 3.01f)
        assertTrue("Expected scaleX >= initialScale but was ${afterZoomIn.scale.scaleX}", afterZoomIn.scale.scaleX >= initialScale * 0.99f)

        val bounds = LightboxOcrGeometry.imageViewportBounds(hostZoomableState)
        assertTrue(bounds.width > 0f && bounds.width.isFinite())
        assertTrue(bounds.height > 0f && bounds.height.isFinite())

        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            pinch(
                start0 = Offset(canvasPx * 0.1f, canvasPx * 0.5f),
                end0 = Offset(canvasPx * 0.45f, canvasPx * 0.5f),
                start1 = Offset(canvasPx * 0.9f, canvasPx * 0.5f),
                end1 = Offset(canvasPx * 0.55f, canvasPx * 0.5f),
                durationMillis = 120,
            )
        }
        composeRule.waitForIdle()

        val afterZoomOut = hostZoomableState.contentTransformation
        assertTrue(afterZoomOut.scale.scaleX.isFinite())
        assertTrue(afterZoomOut.scale.scaleX >= initialScale * 0.99f)
        assertNull(computeSafeTargetZoom(hostZoomableState, Float.NaN))
        assertNull(computeSafeTargetZoom(hostZoomableState, Float.POSITIVE_INFINITY))
        assertNull(computeSafeTargetZoom(hostZoomableState, 0f))
        assertNull(computeSafeTargetZoom(hostZoomableState, -2f))
    }

    @Test
    fun `renders and selects Urdu OCR text safely without crashing`() {
        renderHighResPhoto()

        val bounds = LightboxOcrGeometry.imageViewportBounds(hostZoomableState)
        val firstCenter = Offset(
            x = bounds.left + bounds.width * 0.5f,
            y = bounds.top + bounds.height * 0.26f,
        )
        composeRule.onNodeWithTag(OCR_OVERLAY_TEST_TAG).performTouchInput {
            click(firstCenter)
        }
        composeRule.waitForIdle()

        assertEquals("سلام دنیا", urduOcr.selectedSubstringOrNull(currentRange))
    }
}
