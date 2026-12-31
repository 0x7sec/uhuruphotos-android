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
package com.savvasdalkitsis.uhuruphotos.app.share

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
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import coil.ImageLoader
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.ServerKindState
import com.savvasdalkitsis.uhuruphotos.foundation.image.api.model.LocalThumbnailImageLoader
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.ContentTheme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.Theme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeContrast
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeMode
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ShareUploadSheetTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<ComponentActivity>

    private val avatar = AvatarState(
        initials = "MG",
        userFullName = "Mukhlas Ghafoor",
        serverUrl = "http://192.168.1.5:8000",
        serverKind = ServerKindState.LOCAL,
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
        state: ShareUploadScreenState,
        onUpload: () -> Unit = {},
        onRemoveItem: (String) -> Unit = {},
        onRetry: () -> Unit = {},
        onOpenApp: () -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        val loader = ImageLoader(RuntimeEnvironment.getApplication())
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                ComposeResourcesContext()
                CompositionLocalProvider(LocalThumbnailImageLoader provides loader) {
                    ContentTheme(ThemeMode.default, ThemeContrast.default, Theme.default) {
                        ShareUploadSheet(
                            state = state,
                            onUpload = onUpload,
                            onRemoveItem = onRemoveItem,
                            onRetry = onRetry,
                            onOpenApp = onOpenApp,
                            onDismiss = onDismiss,
                        )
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
    fun `shows single item preview, account with server kind instead of url, and invokes upload`() {
        var uploaded = false
        render(
            state = ShareUploadScreenState(
                avatarState = avatar,
                phase = ShareUploadPhase.Ready(
                    items = persistentListOf(
                        SharedPreviewItem("content://1", "sunset.jpg", "image/jpeg", 2_097_152L, false)
                    ),
                    skippedCount = 0,
                ),
            ),
            onUpload = { uploaded = true },
        )

        composeRule.onNodeWithText("Upload to UhuruPhotos").assertIsDisplayed()
        composeRule.onNodeWithText("Mukhlas Ghafoor").assertIsDisplayed()
        composeRule.onNodeWithText("Local server").assertIsDisplayed()
        composeRule.onNodeWithText("sunset.jpg").assertIsDisplayed()
        composeRule.onNodeWithText("Upload").performClick()

        assertTrue(uploaded)
    }

    @Test
    fun `shows multi-item strip, summary with skipped files note, and item count button`() {
        render(
            state = ShareUploadScreenState(
                avatarState = avatar.copy(serverKind = ServerKindState.PUBLIC),
                phase = ShareUploadPhase.Ready(
                    items = persistentListOf(
                        SharedPreviewItem("content://1", "a.jpg", "image/jpeg", 1_048_576L, false),
                        SharedPreviewItem("content://2", "b.mp4", "video/mp4", 3_145_728L, true),
                    ),
                    skippedCount = 1,
                ),
            )
        )

        composeRule.onNodeWithText("Public server").assertIsDisplayed()
        composeRule.onNodeWithText("1 photo • 1 video • 4.0 MB").assertIsDisplayed()
        composeRule.onNodeWithText("1 unsupported file skipped").assertIsDisplayed()
        composeRule.onNodeWithText("Upload 2 items").assertIsDisplayed()
    }

    @Test
    fun `shows staging progress and cancels when cancel is clicked`() {
        var cancelled = false
        render(
            state = ShareUploadScreenState(
                avatarState = avatar,
                phase = ShareUploadPhase.Staging(completed = 2, total = 5),
            ),
            onDismiss = { cancelled = true },
        )

        composeRule.onNodeWithText("Preparing 2 of 5…").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()

        assertTrue(cancelled)
    }

    @Test
    fun `shows sign in prompt with open app action when no server is configured`() {
        var opened = false
        render(
            state = ShareUploadScreenState(phase = ShareUploadPhase.NotSignedIn),
            onOpenApp = { opened = true },
        )

        composeRule.onNodeWithText("Open UhuruPhotos").performClick()

        assertTrue(opened)
    }

    @Test
    fun `shows retry action when upload capability check fails`() {
        var retried = false
        render(
            state = ShareUploadScreenState(phase = ShareUploadPhase.UploadUnavailable(notAllowed = false)),
            onRetry = { retried = true },
        )

        composeRule.onNodeWithText("Retry").performClick()

        assertTrue(retried)
    }

    @Test
    fun `shows unsupported media and preparation error states cleanly`() {
        render(state = ShareUploadScreenState(phase = ShareUploadPhase.NoSupportedMedia))
        composeRule.onNodeWithText("Only photos and videos can be uploaded to UhuruPhotos.").assertIsDisplayed()
        scenario.close()

        render(state = ShareUploadScreenState(phase = ShareUploadPhase.Error))
        composeRule.onNodeWithText("Could not read the selected files for upload.").assertIsDisplayed()
    }
}
