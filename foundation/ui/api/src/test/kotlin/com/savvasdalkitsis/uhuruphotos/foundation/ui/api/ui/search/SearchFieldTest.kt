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

package com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.search

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.window.LocalWindowSize
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchFieldTest {

    @get:Rule
    val composeRule = createComposeRule()

    private data class FakeSuggestion(
        override val filterable: String,
        override val type: String = "recent",
    ) : SearchSuggestion

    @Test
    fun `hides suggestions popup when unfocused even if latestQuery is non-empty`() {
        showField(
            latestQuery = "cat",
            suggestions = listOf(FakeSuggestion("cat")),
            autoFocus = false,
        )

        composeRule.onNodeWithText("cat").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Clear").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodes(androidx.compose.ui.test.hasText("cat")).fetchSemanticsNodes().size)
    }

    @Test
    fun `shows recent suggestions when focused even with empty query and ignores blank submit`() {
        val submitted = mutableListOf<String>()
        showField(
            latestQuery = "",
            suggestions = listOf(FakeSuggestion("vacation")),
            autoFocus = true,
            onSearchFor = { submitted += it },
        )

        composeRule.onNodeWithText("vacation").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Search icon").performClick()
        assertEquals(emptyList<String>(), submitted)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    @Test
    fun `keeps focus and renders compact suggestions below text field while typing`() {
        val allSuggestions = listOf("Pakistan", "Paris", "2025", "woman", "skirt").map { FakeSuggestion(it) }
        var filtered by mutableStateOf(allSuggestions)

        composeRule.setContent {
            ComposeResourcesContext()
            CompositionLocalProvider(
                LocalWindowSize provides WindowSizeClass.calculateFromSize(DpSize(400.dp, 800.dp)),
            ) {
                SharedTransitionLayout {
                    SearchField(
                        queryCacheKey = "k",
                        latestQuery = "",
                        autoFocus = true,
                        searchSuggestions = filtered.toImmutableList(),
                        onNewQuery = { q ->
                            filtered = if (q.isBlank()) allSuggestions else allSuggestions.filter {
                                it.filterable.contains(q, ignoreCase = true)
                            }
                        },
                        onSearchFor = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val fieldNode = composeRule.onNode(hasSetTextAction())
        fieldNode.assertIsFocused()

        val fieldBounds = fieldNode.getUnclippedBoundsInRoot()
        val firstSuggestionBounds = composeRule.onNodeWithText("Pakistan").getUnclippedBoundsInRoot()
        assertTrue(firstSuggestionBounds.top >= fieldBounds.bottom)

        fieldNode.performTextInput("p")
        composeRule.waitForIdle()
        fieldNode.assertIsFocused()

        fieldNode.performTextInput("a")
        composeRule.waitForIdle()
        fieldNode.assertIsFocused()
        composeRule.onNodeWithText("Pakistan").assertIsDisplayed()
        composeRule.onNodeWithText("Paris").assertIsDisplayed()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    private fun showField(
        latestQuery: String,
        suggestions: List<SearchSuggestion>,
        autoFocus: Boolean,
        onSearchFor: (String) -> Unit = {},
    ) {
        composeRule.setContent {
            ComposeResourcesContext()
            CompositionLocalProvider(
                LocalWindowSize provides WindowSizeClass.calculateFromSize(DpSize(400.dp, 800.dp)),
            ) {
                SharedTransitionLayout {
                    SearchField(
                        queryCacheKey = "k",
                        latestQuery = latestQuery,
                        autoFocus = autoFocus,
                        searchSuggestions = persistentListOf(*suggestions.toTypedArray()),
                        onNewQuery = {},
                        onSearchFor = onSearchFor,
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
}
