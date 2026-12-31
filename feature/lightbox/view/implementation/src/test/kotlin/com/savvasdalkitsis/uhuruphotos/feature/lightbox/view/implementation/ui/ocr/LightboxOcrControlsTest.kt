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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.CopyOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ExitOcrOverlay
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.LightboxAction
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ShareOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ShowOcrTextSheet
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ToggleOcrOverlay
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ToggleSelectAllOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.LightboxActionBar
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxDetailsState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.ContentTheme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.Theme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeContrast
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeMode
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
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
class LightboxOcrControlsTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<ComponentActivity>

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

    private fun render(content: @Composable () -> Unit) {
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                ComposeResourcesContext()
                ContentTheme(ThemeMode.default, ThemeContrast.default, Theme.default) {
                    content()
                }
            }
        }
        composeRule.waitForIdle()
    }

    @OptIn(ExperimentalResourceApi::class)
    @Composable
    private fun ComposeResourcesContext() {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            PreviewContextConfigurationEffect()
        }
    }

    @Test
    fun `floating pill shows when visible and triggers click`() {
        var clicked = false
        render { LightboxOcrPill(visible = true, onClick = { clicked = true }) }

        composeRule.onNodeWithText("Text").assertIsDisplayed().performClick()
        assertTrue(clicked)
    }

    @Test
    fun `ocr action bar dispatches copy, select all, clear, share, all text, and done`() {
        val actions = mutableListOf<LightboxAction>()
        render { LightboxOcrActionBar(hasSelection = false, isFullSelection = false, action = actions::add) }

        composeRule.onNodeWithText("Copy all").performClick()
        composeRule.onNodeWithText("Select all").performClick()
        composeRule.onNodeWithText("Share").performClick()
        composeRule.onNodeWithText("All text").performClick()
        composeRule.onNodeWithText("Done").performClick()

        assertEquals(
            listOf(
                CopyOcrText(),
                ToggleSelectAllOcrText,
                ShareOcrText(),
                ShowOcrTextSheet,
                ExitOcrOverlay,
            ),
            actions,
        )
        scenario.close()

        render { LightboxOcrActionBar(hasSelection = true, isFullSelection = true, action = actions::add) }
        composeRule.onNodeWithText("Copy").assertIsDisplayed()
        composeRule.onNodeWithText("Clear").assertIsDisplayed()
    }

    @Test
    fun `text sheet renders full text, smart chips, and caption button`() {
        var copied = false
        var shared = false
        var usedCaption = false
        val opened = mutableListOf<String>()

        render {
            LightboxOcrTextSheetContent(
                fullText = "Visit https://librephotos.com or email hi@example.com",
                canSaveCaption = true,
                onCopyAll = { copied = true },
                onShare = { shared = true },
                onOpenEntity = opened::add,
                onUseAsCaption = { usedCaption = true },
            )
        }

        composeRule.onNodeWithText("Text in photo").assertIsDisplayed()
        val linkChip = composeRule.onNodeWithText("Open link: librephotos.com")
        assertTrue(linkChip.getUnclippedBoundsInRoot().height <= 48.dp)
        linkChip.performClick()
        composeRule.onNodeWithText("Email: hi@example.com").performClick()
        composeRule.onNodeWithText("Copy all").performClick()
        composeRule.onNodeWithContentDescription("Share").performClick()
        composeRule.onNodeWithText("Use as caption").performClick()

        assertEquals(listOf("https://librephotos.com", "mailto:hi@example.com"), opened)
        assertTrue(copied)
        assertTrue(shared)
        assertTrue(usedCaption)
    }

    @Test
    fun `entity chip row stays single line compact height and scrolls horizontally`() {
        val opened = mutableListOf<String>()
        val entities = listOf(
            OcrEntity(OcrEntityType.URL, "librephotos.com/docs", "https://librephotos.com/docs"),
            OcrEntity(OcrEntityType.EMAIL, "support@example.org", "mailto:support@example.org"),
            OcrEntity(OcrEntityType.PHONE, "200\n76\n74\n150", "tel:2007674150"),
            OcrEntity(OcrEntityType.PHONE, "+92 300 1234567", "tel:+923001234567"),
        )

        render {
            OcrEntityChipRow(
                entities = entities,
                onOpenEntity = opened::add,
            )
        }

        val rowBounds = composeRule.onNodeWithTag(OCR_ENTITY_CHIP_ROW_TAG).getUnclippedBoundsInRoot()
        assertTrue(rowBounds.height <= 56.dp)

        composeRule.onNodeWithTag(OCR_ENTITY_CHIP_ROW_TAG)
            .performScrollToNode(hasText("Call: 200 76 74 150"))
        val sanitizedChip = composeRule.onNodeWithText("Call: 200 76 74 150")
        assertTrue(sanitizedChip.getUnclippedBoundsInRoot().height <= 48.dp)

        composeRule.onNodeWithTag(OCR_ENTITY_CHIP_ROW_TAG)
            .performScrollToNode(hasText("Call: +92 300 1234567"))
        composeRule.onNodeWithText("Call: +92 300 1234567").performClick()

        assertEquals(listOf("tel:+923001234567"), opened)
    }

    @Test
    fun `toolbar button appears only for photos with ocr text and toggles mode`() {
        val actions = mutableListOf<LightboxAction>()
        val hash = MediaItemHashModel(Md5Hash("h1"), 1)
        val photoWithOcr = SingleMediaItemState(
            id = RemoteIdModel("p1", false, hash),
            details = LightboxDetailsState(ocr = LightboxOcrState(fullText = "Hello")),
            mediaHash = hash,
        )
        val videoWithOcr = SingleMediaItemState(
            id = RemoteIdModel("v1", true, hash),
            details = LightboxDetailsState(ocr = LightboxOcrState(fullText = "Hello")),
            mediaHash = hash,
        )

        render {
            Row {
                LightboxActionBar(
                    state = LightboxState(media = persistentListOf(photoWithOcr)),
                    index = 0,
                    action = actions::add,
                    scrollState = rememberScrollState(),
                )
            }
        }
        composeRule.onNodeWithContentDescription("Select text").assertIsDisplayed().performClick()
        assertEquals(listOf<LightboxAction>(ToggleOcrOverlay), actions)
        scenario.close()

        render {
            Row {
                LightboxActionBar(
                    state = LightboxState(media = persistentListOf(photoWithOcr), ocrOverlayActive = true),
                    index = 0,
                    action = {},
                    scrollState = rememberScrollState(),
                )
            }
        }
        composeRule.onNodeWithContentDescription("Exit text selection").assertIsDisplayed()
        scenario.close()

        render {
            Row {
                LightboxActionBar(
                    state = LightboxState(media = persistentListOf(videoWithOcr)),
                    index = 0,
                    action = {},
                    scrollState = rememberScrollState(),
                )
            }
        }
        composeRule.onNodeWithContentDescription("Select text").assertDoesNotExist()
    }
}
