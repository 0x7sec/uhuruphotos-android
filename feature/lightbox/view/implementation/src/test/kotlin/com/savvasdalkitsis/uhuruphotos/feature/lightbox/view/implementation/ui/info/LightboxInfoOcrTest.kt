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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.info

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.CopyOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.LightboxAction
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ShowOcrTextSheet
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxDetailsState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrBlockState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrPointState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrState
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
class LightboxInfoOcrTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<ComponentActivity>
    private val hash = MediaItemHashModel(Md5Hash("hash1"), 1)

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
        item: SingleMediaItemState,
        onAction: (LightboxAction) -> Unit = {},
        onSelectOnPhoto: () -> Unit = {},
    ) {
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                ComposeResourcesContext()
                ContentTheme(ThemeMode.default, ThemeContrast.default, Theme.default) {
                    LightboxInfoOcr(
                        mediaItem = item,
                        action = onAction,
                        onSelectOnPhoto = onSelectOnPhoto,
                    )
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
    fun `renders ocr details card with copy, view all, and select on photo actions`() {
        val actions = mutableListOf<LightboxAction>()
        var selectedOnPhoto = false
        val block = LightboxOcrBlockState(
            id = 0,
            text = "Order #991",
            topLeft = LightboxOcrPointState(0.1f, 0.1f),
            topRight = LightboxOcrPointState(0.5f, 0.1f),
            bottomRight = LightboxOcrPointState(0.5f, 0.2f),
            bottomLeft = LightboxOcrPointState(0.1f, 0.2f),
        )
        val item = SingleMediaItemState(
            id = RemoteIdModel("photo1", false, hash),
            details = LightboxDetailsState(ocr = LightboxOcrState("Order #991", persistentListOf(block))),
            mediaHash = hash,
        )

        render(item, actions::add) { selectedOnPhoto = true }

        composeRule.onNodeWithText("Text in photo").assertIsDisplayed()
        composeRule.onNodeWithText("Order #991").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Copy all").performClick()
        composeRule.onNodeWithText("View all").performClick()
        composeRule.onNodeWithText("Select on photo").performClick()

        assertEquals(listOf(CopyOcrText("Order #991"), ShowOcrTextSheet), actions)
        assertTrue(selectedOnPhoto)
    }

    @Test
    fun `hides ocr details card when photo has no text`() {
        val item = SingleMediaItemState(
            id = RemoteIdModel("photo2", false, hash),
            details = LightboxDetailsState(ocr = null),
            mediaHash = hash,
        )

        render(item)
        composeRule.onNodeWithText("Text in photo").assertDoesNotExist()
    }
}
