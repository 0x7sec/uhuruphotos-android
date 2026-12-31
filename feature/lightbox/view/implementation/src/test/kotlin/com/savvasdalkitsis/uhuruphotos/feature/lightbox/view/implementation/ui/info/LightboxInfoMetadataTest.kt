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
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxDetailsState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel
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
class LightboxInfoMetadataTest {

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

    private fun render(details: LightboxDetailsState) {
        val item = SingleMediaItemState(
            id = MediaIdModel.RemoteIdModel("hash1", false, MediaItemHashModel(Md5Hash("hash1"), 1)),
            details = details,
        )
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                ComposeResourcesContext()
                ContentTheme(ThemeMode.default, ThemeContrast.default, Theme.default) {
                    LightboxInfoMetadata(mediaItem = item, action = {})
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
    fun `hides remote paths while still showing local path and metadata`() {
        render(
            LightboxDetailsState(
                remotePaths = persistentSetOf("/data/protected_media/secret_path.jpg"),
                localPaths = persistentSetOf("/storage/emulated/0/DCIM/photo.jpg"),
                size = "2.4 MB",
                camera = "Pixel",
            )
        )

        composeRule.onNodeWithText("/data/protected_media/secret_path.jpg").assertDoesNotExist()
        composeRule.onNodeWithText("/storage/emulated/0/DCIM/photo.jpg").assertIsDisplayed()
        composeRule.onNodeWithText("2.4 MB").assertIsDisplayed()
        composeRule.onNodeWithText("Pixel").assertIsDisplayed()
    }

    @Test
    fun `treats details with only remote paths as empty`() {
        val details = LightboxDetailsState(
            remotePaths = persistentSetOf("/data/protected_media/only_remote.jpg"),
        )
        assertTrue(details.isEmpty)

        render(details)

        composeRule.onNodeWithText("/data/protected_media/only_remote.jpg").assertDoesNotExist()
        composeRule.onNodeWithText("Nothing here yet").assertIsDisplayed()
    }
}
