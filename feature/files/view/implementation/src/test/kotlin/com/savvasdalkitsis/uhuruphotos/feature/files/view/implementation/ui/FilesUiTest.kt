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

package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.files.view.api.navigation.FilesNavigationRoute
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ConfirmDelete
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ConfirmRename
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.CreateFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.DownloadFile
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.FilesAction
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenFile
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenInBrowser
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenServerSetup
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.Refresh
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShowCreateFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleFabMenu
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleSearch
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleViewMode
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.UpdateSearchQuery
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileUploadItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesAvailabilityState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.LocalNavigator
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.NavigationRoute
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.PreviewAppTheme
import io.mockk.every
import io.mockk.mockk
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class FilesUiTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<ComponentActivity>

    private val folder = FileItemState(
        name = "Docs",
        relativePath = "Docs",
        downloadPath = "/files/u/alice/Docs/",
        thumbnailUrl = null,
        isDirectory = true,
        sizeBytes = 0L,
        sizeLabel = "",
        modifiedEpochSeconds = 1_700_000_000L,
        modifiedLabel = "Nov 14, 2023",
        extension = "",
        itemCount = 2,
    )
    private val file = FileItemState(
        name = "photo.jpg",
        relativePath = "Docs/photo.jpg",
        downloadPath = "/files/u/alice/Docs/photo.jpg",
        thumbnailUrl = "https://example.com/files/u/alice/Docs/photo.jpg?th=w",
        isDirectory = false,
        sizeBytes = 1_048_576L,
        sizeLabel = "1.0 MB",
        modifiedEpochSeconds = 1_700_000_000L,
        modifiedLabel = "Nov 14, 2023",
        extension = "jpg",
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

    private fun render(state: FilesState, onAction: (FilesAction) -> Unit = {}) {
        val navigator: Navigator = mockk(relaxed = true)
        every { navigator.backStack } returns mutableStateListOf<NavigationRoute>(FilesNavigationRoute)
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                ComposeResourcesContext()
                PreviewAppTheme {
                    CompositionLocalProvider(LocalNavigator provides navigator) {
                        FilesScreen(state = state, action = onAction)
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
    fun `renders list view, breadcrumbs, upload banner, and dispatches folder and file actions`() {
        val actions = mutableListOf<FilesAction>()
        render(
            state = FilesState(
                isLoading = false,
                isBusy = true,
                availability = FilesAvailabilityState.AVAILABLE,
                userRoot = "/files/u/alice/",
                currentPath = "Work/Reports",
                entries = persistentListOf(folder, file),
                canWrite = true,
                activeUploads = persistentListOf(
                    FileUploadItemState("1", "backup.zip", 0.4f, true)
                ),
            ),
            onAction = actions::add,
        )

        composeRule.onNodeWithText("Home").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Work").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Docs").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("photo.jpg").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("Upload files").performClick()
        composeRule.onNodeWithContentDescription("More options").performClick()
        composeRule.onNodeWithText("Grid view").performClick()
        composeRule.onNodeWithContentDescription("More options").performClick()
        composeRule.onNodeWithText("Open in browser").performClick()
        composeRule.onNodeWithContentDescription("Search").performClick()

        assertTrue(OpenFolder("") in actions)
        assertTrue(OpenFolder("Work") in actions)
        assertTrue(OpenFolder("Docs") in actions)
        assertTrue(OpenFile(file) in actions)
        assertTrue(ToggleFabMenu(true) in actions)
        assertTrue(ToggleViewMode in actions)
        assertTrue(OpenInBrowser in actions)
        assertTrue(ToggleSearch(true) in actions)
    }

    @Test
    fun `renders grid view and search empty states`() {
        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.AVAILABLE, userRoot = "/files/u/alice/", entries = persistentListOf(folder, file), isGridView = true))
        composeRule.onNodeWithText("Docs").assertIsDisplayed()
        composeRule.onNodeWithText("photo.jpg").assertIsDisplayed()
        scenario.close()

        val actions = mutableListOf<FilesAction>()
        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.AVAILABLE, userRoot = "/files/u/alice/", searchActive = true, searchQuery = "xyz", entries = persistentListOf()), onAction = actions::add)
        composeRule.onNodeWithText("No matching files found").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close").performClick()
        assertTrue(ToggleSearch(false) in actions)
    }

    @Test
    fun `renders unavailable, unauthenticated, and offline views with recovery actions`() {
        val actions = mutableListOf<FilesAction>()
        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.UNAVAILABLE))
        composeRule.onNodeWithText("File storage (Copyparty) is not enabled on this server.").assertIsDisplayed()
        scenario.close()

        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.UNAUTHENTICATED), onAction = actions::add)
        composeRule.onNodeWithText("Log in").performClick()
        assertTrue(OpenServerSetup in actions)
        scenario.close()

        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.OFFLINE), onAction = actions::add)
        composeRule.onNodeWithText("Retry").performClick()
        assertTrue(Refresh in actions)
        scenario.close()

        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.AVAILABLE))
        composeRule.onNodeWithText("This folder is empty").assertIsDisplayed()
        scenario.close()

        render(state = FilesState(isLoading = true, availability = FilesAvailabilityState.LOADING))
    }

    @Test
    fun `renders fab menu, file actions, create folder, rename, and delete dialogs`() {
        val actions = mutableListOf<FilesAction>()
        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.AVAILABLE, showFabMenu = true), onAction = actions::add)
        composeRule.onNodeWithText("New folder").performClick()
        assertTrue(ShowCreateFolder(true) in actions)
        scenario.close()

        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.AVAILABLE, selectedForActions = file, canMove = true, canDelete = true), onAction = actions::add)
        composeRule.onNodeWithText("Download").performClick()
        assertTrue(DownloadFile(file) in actions)
        scenario.close()

        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.AVAILABLE, showCreateFolderDialog = true), onAction = actions::add)
        composeRule.onNodeWithText("Folder name").performTextInput("Archive")
        composeRule.onNodeWithText("Create").performClick()
        assertTrue(CreateFolder("Archive") in actions)
        scenario.close()

        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.AVAILABLE, renameTarget = file), onAction = actions::add)
        composeRule.onNode(hasText("Rename") and hasClickAction()).performClick()
        assertTrue(ConfirmRename(file, file.name) in actions)
        scenario.close()

        render(state = FilesState(isLoading = false, availability = FilesAvailabilityState.AVAILABLE, deleteTarget = file), onAction = actions::add)
        composeRule.onNode(hasText("Delete") and hasClickAction()).performClick()
        assertTrue(ConfirmDelete(file) in actions)
        scenario.close()
    }

    @Test
    fun `search bar preserves typed spaces and characters when state lags`() {
        val actions = mutableListOf<FilesAction>()
        render(
            state = FilesState(
                isLoading = false,
                availability = FilesAvailabilityState.AVAILABLE,
                userRoot = "/files/u/alice/",
                searchActive = true,
                searchQuery = "",
            ),
            onAction = actions::add,
        )

        composeRule.onNodeWithText("Search files…").performTextInput("my file")
        composeRule.onNodeWithText("my file").assertIsDisplayed()
        assertTrue(UpdateSearchQuery("my file") in actions)
    }

    @Test
    fun `leaving Files screen resets and closes active search`() {
        val actions = mutableListOf<FilesAction>()
        render(
            state = FilesState(
                isLoading = false,
                availability = FilesAvailabilityState.AVAILABLE,
                userRoot = "/files/u/alice/",
                searchActive = true,
                searchQuery = "test",
            ),
            onAction = actions::add,
        )

        scenario.close()
        assertTrue(ToggleSearch(false) in actions)
    }
}
