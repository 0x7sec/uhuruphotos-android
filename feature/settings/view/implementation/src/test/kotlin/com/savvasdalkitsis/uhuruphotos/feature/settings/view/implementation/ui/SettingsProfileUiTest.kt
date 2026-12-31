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
package com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.ChangeUserPassword
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SaveProfileDetails
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SettingsAction
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.ProfileSettingsState
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.SettingsState
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.PreviewAppTheme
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
class SettingsProfileUiTest {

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
        if (::scenario.isInitialized) scenario.close()
    }

    private fun render(content: @Composable () -> Unit) {
        scenario = ActivityScenario.launch(ComponentActivity::class.java)
        scenario.onActivity { activity ->
            activity.setContent {
                ComposeResourcesContext()
                PreviewAppTheme {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        content()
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
    fun `account card edits name and requires current password when changing email`() {
        val actions = mutableListOf<SettingsAction>()
        val state = SettingsState(
            isLoading = false,
            hasRemoteAccess = true,
            avatarState = AvatarState(initials = "MG"),
            profileState = ProfileSettingsState(
                username = "mukhlasg7",
                firstName = "Mukhlas",
                lastName = "Ghafoor",
                email = "",
            ),
        )

        render { SettingsProfileAccount(state, actions::add) }

        composeRule.onNodeWithText("Change photo").assertIsDisplayed()
        composeRule.onNodeWithText("Save profile").assertIsNotEnabled()

        composeRule.onNodeWithText("First name").performTextReplacement("Ali")
        composeRule.onNodeWithText("Save profile").performScrollTo().assertIsEnabled().performClick()
        assertTrue(SaveProfileDetails("Ali", "Ghafoor", "", "") in actions)

        composeRule.onNodeWithText("Email").performScrollTo().performTextInput("invalid")
        composeRule.onNodeWithText("Enter a valid email address").assertIsDisplayed()
        composeRule.onNodeWithText("Save profile").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("Email").performScrollTo().performTextReplacement("ali@example.com")
        composeRule.onNodeWithText("Current password").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save profile").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Current password").performScrollTo().performTextInput("SecretPass1")
        composeRule.onNodeWithText("Save profile").performScrollTo().assertIsEnabled().performClick()
        assertTrue(SaveProfileDetails("Ali", "Ghafoor", "ali@example.com", "SecretPass1") in actions)
    }

    @Test
    fun `password card enforces 8 chars and capital letter policy and dispatches change`() {
        val actions = mutableListOf<SettingsAction>()
        val state = SettingsState(
            isLoading = false,
            hasRemoteAccess = true,
            profileState = ProfileSettingsState(passwordError = "Server hint"),
        )

        render { SettingsProfilePassword(state, actions::add) }

        composeRule.onNodeWithText("Server hint").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("At least 8 characters").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("At least 1 capital letter").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Change password").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("New password").performScrollTo().performTextInput("lowercase")
        composeRule.onNodeWithText("Confirm new password").performScrollTo().performTextInput("lowercase")
        composeRule.onNodeWithText("Current password").performScrollTo().performTextInput("OldPass1")
        composeRule.onNodeWithText("Change password").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("New password").performScrollTo().performTextReplacement("NewPass123")
        composeRule.onNodeWithText("Passwords must match").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Change password").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText("Confirm new password").performScrollTo().performTextReplacement("NewPass123")
        composeRule.onAllNodesWithContentDescription("Show password")[0].performClick()
        composeRule.onNodeWithText("Change password").performScrollTo().assertIsEnabled().performClick()

        assertTrue(ChangeUserPassword("OldPass1", "NewPass123", "NewPass123") in actions)
    }

    @Test
    fun `renders uploading and saving progress states cleanly`() {
        val busyState = SettingsState(
            isLoading = false,
            hasRemoteAccess = true,
            profileState = ProfileSettingsState(
                firstName = "Mukhlas",
                isUploadingAvatar = true,
                isSavingProfile = true,
                isChangingPassword = true,
                profileError = "Upload error",
            ),
        )
        render {
            SettingsProfileAccount(busyState) {}
            SettingsProfilePassword(busyState) {}
        }
        composeRule.onNodeWithText("Upload error").assertIsDisplayed()
        composeRule.onNodeWithText("Change photo").assertIsNotEnabled()
    }
}
