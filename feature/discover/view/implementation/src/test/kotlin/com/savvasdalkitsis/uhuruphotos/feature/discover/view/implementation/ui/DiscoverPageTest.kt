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

package com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.api.navigation.DiscoverNavigationRoute
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.actions.DiscoverAction
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.actions.ResetSearch
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.DiscoverState
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.navigation.FeedNavigationRoute
import com.savvasdalkitsis.uhuruphotos.feature.search.view.api.navigation.SearchNavigationRoute
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.LocalNavigator
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.NavigationRoute
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.PreviewAppTheme
import io.mockk.every
import io.mockk.mockk
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DiscoverPageTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `resets search when switching away from Discover tab`() {
        val backStack = mutableStateListOf<NavigationRoute>(FeedNavigationRoute, DiscoverNavigationRoute)
        val actions = mutableListOf<DiscoverAction>()
        var showDiscover by mutableStateOf(true)

        renderDiscover(backStack, DiscoverState(isSearchEnabled = true, latestQuery = "certificate"), { showDiscover }, actions::add)

        composeRule.runOnIdle {
            backStack.clear()
            backStack.add(FeedNavigationRoute)
        }
        composeRule.waitForIdle()
        showDiscover = false
        composeRule.waitForIdle()

        assertEquals(listOf<DiscoverAction>(ResetSearch), actions)
    }

    @Test
    fun `resets search when Discover is disposed immediately after leaving back stack`() {
        val backStack = mutableStateListOf<NavigationRoute>(FeedNavigationRoute, DiscoverNavigationRoute)
        val actions = mutableListOf<DiscoverAction>()
        var showDiscover by mutableStateOf(true)

        renderDiscover(backStack, DiscoverState(isSearchEnabled = true, latestQuery = "certificate"), { showDiscover }, actions::add)

        composeRule.runOnIdle {
            backStack.remove(DiscoverNavigationRoute)
            showDiscover = false
        }
        composeRule.waitForIdle()

        assertEquals(listOf<DiscoverAction>(ResetSearch), actions)
    }

    @Test
    fun `preserves search when navigating to a child route on top of Discover`() {
        val backStack = mutableStateListOf<NavigationRoute>(FeedNavigationRoute, DiscoverNavigationRoute)
        val actions = mutableListOf<DiscoverAction>()
        var showDiscover by mutableStateOf(true)

        renderDiscover(backStack, DiscoverState(isSearchEnabled = true, latestQuery = "certificate"), { showDiscover }, actions::add)

        composeRule.runOnIdle {
            backStack.add(SearchNavigationRoute("certificate"))
            showDiscover = false
        }
        composeRule.waitForIdle()

        assertEquals(emptyList<DiscoverAction>(), actions)
    }

    @Test
    fun `resets search when reselecting Discover tab`() {
        val backStack = mutableStateListOf<NavigationRoute>(FeedNavigationRoute, DiscoverNavigationRoute)
        val actions = mutableListOf<DiscoverAction>()

        renderDiscover(backStack, DiscoverState(isSearchEnabled = true, latestQuery = "certificate"), { true }, actions::add)

        composeRule.onNode(hasText("Discover") and hasClickAction()).performClick()
        composeRule.waitForIdle()

        assertEquals(listOf<DiscoverAction>(ResetSearch), actions)
    }

    private fun renderDiscover(
        backStack: SnapshotStateList<NavigationRoute>,
        state: DiscoverState,
        visible: () -> Boolean,
        onAction: (DiscoverAction) -> Unit,
    ) {
        val navigator: Navigator = mockk(relaxed = true)
        every { navigator.backStack } returns backStack
        composeRule.setContent {
            ComposeResourcesContext()
            PreviewAppTheme {
                AnimatedContent(targetState = Unit) {
                    CompositionLocalProvider(
                        LocalNavigator provides navigator,
                        LocalNavAnimatedContentScope provides this,
                    ) {
                        SharedTransitionLayout {
                            if (visible()) {
                                DiscoverPage(
                                    state = state,
                                    action = onAction,
                                )
                            }
                        }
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
}
