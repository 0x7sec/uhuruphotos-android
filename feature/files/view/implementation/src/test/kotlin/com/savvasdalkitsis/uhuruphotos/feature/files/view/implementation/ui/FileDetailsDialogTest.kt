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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.files.view.api.navigation.FilesNavigationRoute
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.FilesActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.FilesAction
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShowFileDetails
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesAvailabilityState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.LocalNavigator
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.NavigationRoute
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.PreviewAppTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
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
class FileDetailsDialogTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<ComponentActivity>

    private val apkFile = FileItemState(
        name = "callerid-2.1.0.apk",
        relativePath = "Apps/callerid-2.1.0.apk",
        downloadPath = "/files/u/alice/Apps/callerid-2.1.0.apk",
        thumbnailUrl = null,
        isDirectory = false,
        sizeBytes = 2_097_152L,
        sizeLabel = "2.0 MB",
        modifiedEpochSeconds = 1_767_200_000L,
        modifiedLabel = "Dec 31, 2025",
        extension = "apk",
    )
    private val smallFile = apkFile.copy(
        name = "readme",
        relativePath = "readme",
        sizeBytes = 512L,
        sizeLabel = "512 B",
        modifiedEpochSeconds = 0L,
        extension = "",
    )
    private val folder = FileItemState(
        name = "Backups",
        relativePath = "Backups",
        downloadPath = "/files/u/alice/Backups/",
        thumbnailUrl = null,
        isDirectory = true,
        sizeBytes = 0L,
        sizeLabel = "",
        modifiedEpochSeconds = 1_767_200_000L,
        modifiedLabel = "Dec 31, 2025",
        extension = "",
        itemCount = 3,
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
    fun `formats file and folder properties cleanly`() {
        assertEquals("Folder", FileDetailsFormatter.formatType(true, "", "Folder", "File"))
        assertEquals("File", FileDetailsFormatter.formatType(false, "", "Folder", "File"))
        assertEquals("APK (application/vnd.android.package-archive)", FileDetailsFormatter.formatType(false, "apk", "Folder", "File") { "application/vnd.android.package-archive" })
        assertEquals("BIN", FileDetailsFormatter.formatType(false, "bin", "Folder", "File") { null })
        assertEquals("2.0 MB" to "2,097,152", FileDetailsFormatter.formatDetailedSize(2_097_152L))
        assertEquals("512 B" to null, FileDetailsFormatter.formatDetailedSize(512L))
        assertEquals("Home", FileDetailsFormatter.formatLocation("callerid.apk", "Home"))
        assertEquals("Home / Apps / Releases", FileDetailsFormatter.formatLocation("Apps/Releases/callerid.apk", "Home"))
        assertEquals("/Apps/callerid.apk", FileDetailsFormatter.formatPath("Apps/callerid.apk"))
        assertEquals("/", FileDetailsFormatter.formatPath(""))
        assertEquals("", FileDetailsFormatter.formatModified(0L))
        assertTrue(FileDetailsFormatter.formatModified(1_767_200_000L).isNotEmpty())
    }

    @Test
    fun `ShowFileDetails opens details target and clears action sheet selection`() = runTest {
        val context = FilesActionsContext(mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true))
        val initial = FilesState(selectedForActions = apkFile)

        val opened = with(ShowFileDetails(apkFile)) { context.handle(initial) }
            .toList()
            .fold(initial) { acc, mutation -> mutation.reduce(acc) }
        assertEquals(apkFile, opened.detailsTarget)
        assertNull(opened.selectedForActions)

        val closed = with(ShowFileDetails(null)) { context.handle(opened) }
            .toList()
            .fold(opened) { acc, mutation -> mutation.reduce(acc) }
        assertNull(closed.detailsTarget)
    }

    @Test
    fun `three-dots menu offers Details option for files and folders`() {
        val actions = mutableListOf<FilesAction>()
        render(
            state = FilesState(
                isLoading = false,
                availability = FilesAvailabilityState.AVAILABLE,
                selectedForActions = apkFile,
            ),
            onAction = actions::add,
        )
        composeRule.onNodeWithText("Details").assertIsDisplayed().performClick()
        assertTrue(ShowFileDetails(apkFile) in actions)
        scenario.close()

        actions.clear()
        render(
            state = FilesState(
                isLoading = false,
                availability = FilesAvailabilityState.AVAILABLE,
                selectedForActions = folder,
            ),
            onAction = actions::add,
        )
        composeRule.onNodeWithText("Details").assertIsDisplayed().performClick()
        assertTrue(ShowFileDetails(folder) in actions)
    }

    @Test
    fun `details dialog shows file and folder properties and dismisses on Close`() {
        val actions = mutableListOf<FilesAction>()
        render(
            state = FilesState(
                isLoading = false,
                availability = FilesAvailabilityState.AVAILABLE,
                detailsTarget = apkFile,
            ),
            onAction = actions::add,
        )
        composeRule.onNodeWithText("Details").assertIsDisplayed()
        composeRule.onNodeWithText("callerid-2.1.0.apk").assertIsDisplayed()
        composeRule.onNodeWithText("2.0 MB (2,097,152 bytes)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Home / Apps").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("/Apps/callerid-2.1.0.apk").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        assertTrue(ShowFileDetails(null) in actions)
        scenario.close()

        render(
            state = FilesState(
                isLoading = false,
                availability = FilesAvailabilityState.AVAILABLE,
                detailsTarget = folder,
            ),
        )
        composeRule.onNodeWithText("Backups").assertIsDisplayed()
        composeRule.onNodeWithText("Folder").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("3 items").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Home") and !hasClickAction()).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("/Backups").performScrollTo().assertIsDisplayed()
        scenario.close()

        render(
            state = FilesState(
                isLoading = false,
                availability = FilesAvailabilityState.AVAILABLE,
                detailsTarget = smallFile,
            ),
        )
        composeRule.onNodeWithText("readme").assertIsDisplayed()
        composeRule.onNodeWithText("512 B").performScrollTo().assertIsDisplayed()
    }
}
