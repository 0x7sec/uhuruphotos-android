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
package com.savvasdalkitsis.uhuruphotos.feature.account.view.api.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.savvasdalkitsis.uhuruphotos.feature.account.view.api.ui.state.AccountOverviewState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.ServerKindState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.SyncState
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.PreviewAppTheme
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AccountOverviewTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shows local server label instead of url below user name`() {
        val localUrl = "http://192.168.1.5:8000"
        showOverview(
            AccountOverviewState(
                showUserAndServerDetails = true,
                avatarState = AvatarState(
                    initials = "AL",
                    userFullName = "Ada Lovelace",
                    serverUrl = localUrl,
                    serverKind = ServerKindState.LOCAL,
                    syncState = SyncState.GOOD,
                ),
            )
        )

        composeRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
        composeRule.onNodeWithText("Local server").assertIsDisplayed()
        composeRule.onAllNodesWithText(localUrl).assertCountEquals(0)
    }

    @Test
    fun `shows public server label instead of url below user name`() {
        val publicUrl = "https://photos.example.com"
        showOverview(
            AccountOverviewState(
                showUserAndServerDetails = true,
                avatarState = AvatarState(
                    initials = "AL",
                    userFullName = "Ada Lovelace",
                    serverUrl = publicUrl,
                    serverKind = ServerKindState.PUBLIC,
                    syncState = SyncState.GOOD,
                ),
            )
        )

        composeRule.onNodeWithText("Ada Lovelace").assertIsDisplayed()
        composeRule.onNodeWithText("Public server").assertIsDisplayed()
        composeRule.onAllNodesWithText(publicUrl).assertCountEquals(0)
    }

    @Test
    fun `shows app title when user and server details are hidden`() {
        showOverview(
            AccountOverviewState(
                showLogIn = true,
                showUserAndServerDetails = false,
                avatarState = AvatarState(syncState = SyncState.GOOD),
            )
        )

        composeRule.onNodeWithText("UhuruPhotos").assertIsDisplayed()
        composeRule.onAllNodesWithText("Local server").assertCountEquals(0)
        composeRule.onAllNodesWithText("Public server").assertCountEquals(0)
    }

    @Test
    fun `triggers close callback from header`() {
        var closed = false
        showOverview(
            state = AccountOverviewState(
                showUserAndServerDetails = true,
                avatarState = AvatarState(
                    initials = "AL",
                    userFullName = "Ada Lovelace",
                    serverKind = ServerKindState.PUBLIC,
                    syncState = SyncState.GOOD,
                ),
            ),
            onClose = { closed = true },
        )

        composeRule.onNodeWithContentDescription("Close").performClick()

        assertTrue(closed)
    }

    @Test
    fun `renders all account overview previews`() {
        composeRule.setContent {
            ComposeResourcesContext()
            AccountOverviewPreview()
            AccountOverviewDarkPreview()
            AccountOverviewPreviewLoggedOut()
            AccountOverviewPreviewSmall()
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Public server").assertCountEquals(3)
        composeRule.onNodeWithText("UhuruPhotos").assertIsDisplayed()
    }

    private fun showOverview(
        state: AccountOverviewState,
        onClose: () -> Unit = {},
    ) {
        composeRule.setContent {
            ComposeResourcesContext()
            PreviewAppTheme {
                AccountOverview(
                    state = state,
                    onClose = onClose,
                )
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
}
