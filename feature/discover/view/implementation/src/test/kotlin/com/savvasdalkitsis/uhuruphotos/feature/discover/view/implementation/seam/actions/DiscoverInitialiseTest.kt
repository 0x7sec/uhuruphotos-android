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
package com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.actions

import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.ServerTokenModel
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.catalogue.auto.domain.api.usecase.AutoAlbumsUseCase
import com.savvasdalkitsis.uhuruphotos.feature.catalogue.user.domain.api.usecase.UserAlbumsUseCase
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.people.People
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.DiscoverState
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.api.usecase.FeedUseCase
import com.savvasdalkitsis.uhuruphotos.feature.heatmap.domain.api.usecase.HeatMapUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalPermissions
import com.savvasdalkitsis.uhuruphotos.feature.people.domain.api.usecase.PeopleUseCase
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.api.usecase.SearchUseCase
import com.savvasdalkitsis.uhuruphotos.feature.settings.domain.api.usecase.SettingsUIUseCase
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.model.WelcomeStatus
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.WelcomeUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.Locations.TRAFALGAR_SQUARE
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverInitialiseTest {

    private val person = People(1, "Alice", 5, "/face.jpg", null)

    @Test
    fun `shows single person, refreshes people once, updates recent deletion, and clears on logout`() = runTest {
        val welcome = MutableStateFlow(WelcomeStatus(LocalPermissions.RequiresPermissions(emptyList()), ServerTokenModel.ValidModel("token")))
        val recent = MutableStateFlow(listOf("sunset", "beach"))
        val peopleUseCase = mockk<PeopleUseCase> {
            every { observePeopleByPhotoCount() } returns flowOf(Ok(listOf(person)))
            every { observePeopleByName() } returns flowOf(listOf(person))
        }
        val searchUseCase = mockk<SearchUseCase> {
            every { getRecentTextSearches() } returns recent
            every { getSearchSuggestions() } returns flowOf(emptyList())
            every { getRandomSearchSuggestion() } returns flowOf("sunset")
        }
        val context = DiscoverActionsContext(
            feedUseCase = mockk<FeedUseCase>(relaxed = true) {
                every { observeFeed(any(), any()) } returns flowOf(emptyList())
                every { observeFeedDisplay() } returns emptyFlow()
            },
            settingsUIUseCase = mockk<SettingsUIUseCase>(relaxed = true) {
                every { observeShowLibrary() } returns flowOf(true)
                every { observeSearchSuggestionsEnabledMode() } returns flowOf(true)
            },
            peopleUseCase = peopleUseCase,
            serverUseCase = mockk<ServerUseCase>(relaxed = true) {
                every { getActiveServerUrl() } returns "https://server"
                every { getServerUrl() } returns "https://server"
            },
            searchUseCase = searchUseCase,
            heatMapUseCase = mockk<HeatMapUseCase>(relaxed = true) {
                every { observeViewport() } returns flowOf(TRAFALGAR_SQUARE)
            },
            uiUseCase = mockk(relaxed = true),
            toaster = mockk(relaxed = true),
            navigator = mockk(relaxed = true),
            welcomeUseCase = mockk<WelcomeUseCase> {
                every { observeWelcomeStatus() } returns welcome
            },
            userAlbumsUseCase = mockk<UserAlbumsUseCase> {
                every { observeUserAlbums() } returns flowOf(emptyList())
            },
            autoAlbumsUseCase = mockk<AutoAlbumsUseCase> {
                every { observeAutoAlbums() } returns flowOf(emptyList())
            },
            preferences = mockk(relaxed = true) {
                every { observeBoolean(any(), any()) } returns flowOf(true)
            },
        )

        var state = DiscoverState()
        val job = launch {
            with(Initialise) { context.handle(DiscoverState()) }.collect {
                state = it.reduce(state)
            }
        }
        runCurrent()

        assertEquals(listOf("Alice"), state.people.map { it.name })
        assertEquals(listOf("sunset", "beach", "Alice"), state.searchSuggestions.map { it.filterable })
        verify(exactly = 1) { peopleUseCase.observePeopleByPhotoCount() }

        recent.value = listOf("beach")
        runCurrent()
        assertEquals(listOf("beach", "Alice"), state.searchSuggestions.map { it.filterable })

        welcome.value = WelcomeStatus(LocalPermissions.RequiresPermissions(emptyList()), ServerTokenModel.NotFoundModel)
        runCurrent()
        assertEquals(emptyList<Any>(), state.people)
        assertNull(state.suggestion)
        assertEquals(emptyList<Any>(), state.searchSuggestions)
        assertEquals("", state.latestQuery)

        job.cancel()
    }

    @Test
    fun `resets search query and survives cancelled exit before next initialise`() = runTest {
        val welcome = MutableStateFlow(WelcomeStatus(LocalPermissions.RequiresPermissions(emptyList()), ServerTokenModel.ValidModel("token")))
        val context = DiscoverActionsContext(
            feedUseCase = mockk<FeedUseCase>(relaxed = true) {
                every { observeFeed(any(), any()) } returns flowOf(emptyList())
                every { observeFeedDisplay() } returns emptyFlow()
            },
            settingsUIUseCase = mockk<SettingsUIUseCase>(relaxed = true) {
                every { observeShowLibrary() } returns flowOf(true)
                every { observeSearchSuggestionsEnabledMode() } returns flowOf(false)
            },
            peopleUseCase = mockk<PeopleUseCase> {
                every { observePeopleByPhotoCount() } returns flowOf(Ok(emptyList()))
                every { observePeopleByName() } returns flowOf(emptyList())
            },
            serverUseCase = mockk<ServerUseCase>(relaxed = true) {
                every { getActiveServerUrl() } returns "https://server"
                every { getServerUrl() } returns "https://server"
            },
            searchUseCase = mockk<SearchUseCase> {
                every { getRecentTextSearches() } returns flowOf(emptyList())
                every { getSearchSuggestions() } returns flowOf(emptyList())
                every { getRandomSearchSuggestion() } returns emptyFlow()
            },
            heatMapUseCase = mockk<HeatMapUseCase>(relaxed = true) {
                every { observeViewport() } returns flowOf(TRAFALGAR_SQUARE)
            },
            uiUseCase = mockk(relaxed = true),
            toaster = mockk(relaxed = true),
            navigator = mockk(relaxed = true),
            welcomeUseCase = mockk<WelcomeUseCase> {
                every { observeWelcomeStatus() } returns welcome
            },
            userAlbumsUseCase = mockk<UserAlbumsUseCase> {
                every { observeUserAlbums() } returns flowOf(emptyList())
            },
            autoAlbumsUseCase = mockk<AutoAlbumsUseCase> {
                every { observeAutoAlbums() } returns flowOf(emptyList())
            },
            preferences = mockk(relaxed = true) {
                every { observeBoolean(any(), any()) } returns flowOf(false)
            },
        )

        context.changeQuery("certificate")
        val initial = DiscoverState(latestQuery = "certificate", queryCacheKey = "old-key")
        val mutations = with(ResetSearch) { context.handle(initial) }.toList()
        val afterReset = mutations.fold(initial) { acc, mutation -> mutation.reduce(acc) }

        assertEquals("", context.queryFilter.first())
        assertEquals("", afterReset.latestQuery)
        assertNotEquals("old-key", afterReset.queryCacheKey)

        context.changeQuery("invoice")
        val staleState = DiscoverState(latestQuery = "invoice", queryCacheKey = "stale-key")
        with(ResetSearch) { context.handle(staleState) }

        var resumedState = staleState
        val job = launch {
            with(Initialise) { context.handle(staleState) }.collect {
                resumedState = it.reduce(resumedState)
            }
        }
        runCurrent()

        assertEquals("", context.queryFilter.first())
        assertEquals("", resumedState.latestQuery)
        assertNotEquals("stale-key", resumedState.queryCacheKey)

        job.cancel()
    }
}
