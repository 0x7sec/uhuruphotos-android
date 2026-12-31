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
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.LightboxAction
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.SaveCaption
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.SearchCaptionSelected
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxDetailsState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.ContentTheme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.Theme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeContrast
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeMode
import kotlinx.collections.immutable.persistentSetOf
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.After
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
class LightboxInfoCaptionAndThingsTest {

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

    private fun render(item: SingleMediaItemState, onAction: (LightboxAction) -> Unit = {}) {
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                ComposeResourcesContext()
                ContentTheme(ThemeMode.default, ThemeContrast.default, Theme.default) {
                    Column {
                        LightboxInfoCaption(mediaItem = item, action = onAction)
                        LightboxInfoThings(mediaItem = item, action = onAction)
                    }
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
    fun `renders editable caption and dispatches SaveCaption on save`() {
        val actions = mutableListOf<LightboxAction>()
        val item = SingleMediaItemState(
            id = RemoteIdModel("hash1", false, hash),
            details = LightboxDetailsState(userCaption = null),
            mediaHash = hash,
        )
        render(item, actions::add)

        composeRule.onNodeWithText("Caption").assertIsDisplayed()
        composeRule.onNodeWithText("Add a caption").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Add a caption").performTextInput("My certificate")
        composeRule.onNodeWithText("Save").performClick()

        assertTrue(SaveCaption(item, "My certificate") in actions)
    }

    @Test
    fun `shows existing caption, allows cancel, and hides caption editor for local-only media`() {
        val remoteItem = SingleMediaItemState(
            id = RemoteIdModel("hash1", false, hash),
            details = LightboxDetailsState(userCaption = "Existing caption"),
            mediaHash = hash,
        )
        render(remoteItem)
        composeRule.onNodeWithText("Existing caption").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Edit").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Existing caption").assertIsDisplayed()
        scenario.close()

        val localItem = SingleMediaItemState(
            id = LocalIdModel(1L, 1, false, "content://1", "", hash),
            details = LightboxDetailsState(),
            mediaHash = hash,
        )
        render(localItem)
        composeRule.onNodeWithText("Caption").assertDoesNotExist()
    }

    @Test
    fun `renders read-only Things pills and searches when tapped`() {
        val actions = mutableListOf<LightboxAction>()
        val item = SingleMediaItemState(
            id = RemoteIdModel("hash1", false, hash),
            details = LightboxDetailsState(things = persistentSetOf("certificate", "document")),
            mediaHash = hash,
        )
        render(item, actions::add)

        composeRule.onNodeWithText("Things").assertIsDisplayed()
        composeRule.onNodeWithText("CERTIFICATE").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("DOCUMENT").assertIsDisplayed()
        assertTrue(SearchCaptionSelected("certificate") in actions)
    }
}
