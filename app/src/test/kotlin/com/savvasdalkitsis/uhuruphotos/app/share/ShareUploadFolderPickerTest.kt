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
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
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
import org.junit.Assert.assertEquals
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
class ShareUploadFolderPickerTest {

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
        callbacks: ShareFolderPickerCallbacks = ShareFolderPickerCallbacks(),
        onUpload: () -> Unit = {},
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
                            onRemoveItem = {},
                            onRetry = {},
                            onOpenApp = {},
                            onDismiss = {},
                            folderPickerCallbacks = callbacks,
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
    fun `renders UP Files share screen with chosen folder and triggers folder picker`() {
        var openedPicker = false
        render(
            state = ShareUploadScreenState(
                avatarState = avatar,
                phase = ShareUploadPhase.Ready(
                    items = persistentListOf(
                        SharedPreviewItem("content://1", "report.pdf", "application/pdf", 2_097_152L, false, isMedia = false),
                        SharedPreviewItem("content://2", "data.zip", "application/zip", 3_145_728L, false, isMedia = false),
                    ),
                    skippedCount = 0,
                    filesDestinationPath = "Docs/Tax",
                    filesUserRoot = "/files/u/alice",
                ),
            ),
            callbacks = ShareFolderPickerCallbacks(onOpen = { openedPicker = true }),
        )

        composeRule.onNodeWithText("Upload to UP Files").assertIsDisplayed()
        composeRule.onNodeWithText("Home / Docs / Tax").assertIsDisplayed()
        composeRule.onNodeWithText("Choose folder").performClick()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("report.pdf"))
        composeRule.onNodeWithText("report.pdf").assertIsDisplayed()
        composeRule.onNodeWithText("2 files • 5.0 MB").assertIsDisplayed()

        assertTrue(openedPicker)
    }

    @Test
    fun `renders mixed media and file share with separate destination headers`() {
        render(
            state = ShareUploadScreenState(
                avatarState = avatar,
                phase = ShareUploadPhase.Ready(
                    items = persistentListOf(
                        SharedPreviewItem("content://1", "pic.jpg", "image/jpeg", 1_048_576L, false, isMedia = true),
                        SharedPreviewItem("content://2", "notes.pdf", "application/pdf", 1_048_576L, false, isMedia = false),
                    ),
                    skippedCount = 0,
                    filesDestinationPath = "",
                    filesUserRoot = "/files/u/alice",
                ),
            ),
        )

        composeRule.onNodeWithText("Upload to UhuruPhotos").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Photos & videos → LibrePhotos Feed"))
        composeRule.onNodeWithText("Photos & videos → LibrePhotos Feed").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Other files → UP Files"))
        composeRule.onNodeWithText("Other files → UP Files").assertIsDisplayed()
        composeRule.onNodeWithText("1 photo • 1 file • 2.0 MB").assertIsDisplayed()
    }

    @Test
    fun `renders browseable folder picker and confirms selection`() {
        val browsed = mutableListOf<String>()
        var confirmed = false
        render(
            state = ShareUploadScreenState(
                folderPicker = ShareFolderPickerState(
                    isOpen = true,
                    currentPath = "Docs",
                    folders = persistentListOf(ShareFolderEntry("Reports", "Docs/Reports", 4)),
                ),
            ),
            callbacks = ShareFolderPickerCallbacks(
                onBrowse = browsed::add,
                onConfirm = { confirmed = true },
            ),
        )

        composeRule.onNodeWithText("Select folder").assertIsDisplayed()
        composeRule.onNodeWithText("Reports").performClick()
        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Use this folder").performClick()
        assertEquals(listOf("Docs/Reports", ""), browsed)
        assertTrue(confirmed)
    }

    @Test
    fun `creates folder from dialog in folder picker`() {
        var createdName = ""
        render(
            state = ShareUploadScreenState(
                folderPicker = ShareFolderPickerState(
                    isOpen = true,
                    currentPath = "",
                    showCreateFolderDialog = true,
                ),
            ),
            callbacks = ShareFolderPickerCallbacks(onCreateFolder = { createdName = it }),
        )
        composeRule.onNodeWithText("Folder name").performTextInput("Receipts")
        composeRule.onNodeWithText("Create").performClick()
        assertEquals("Receipts", createdName)
    }

    @Test
    fun `renders files unavailable message when Copyparty is not configured`() {
        render(state = ShareUploadScreenState(phase = ShareUploadPhase.FilesUnavailable))
        composeRule.onNodeWithText("File storage (Copyparty) is not enabled on this server.").assertIsDisplayed()
    }
}
