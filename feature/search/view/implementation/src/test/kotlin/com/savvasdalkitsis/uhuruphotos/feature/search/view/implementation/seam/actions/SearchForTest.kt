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
package com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.seam.actions

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaCollectionModel
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.api.usecase.SearchUseCase
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.seam.SearchActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.ui.state.SearchState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import usecase.ToasterUseCase

@OptIn(ExperimentalCoroutinesApi::class)
class SearchForTest {

    @Test
    fun `finishes a successful search with no results without showing an error`() = runTest {
        val searchUseCase = mockk<SearchUseCase> {
            coEvery { addSearchToRecentSearches("cat") } returns Unit
            every { observeSearchResults("cat") } returns flowOf(emptyList())
            coEvery { refreshSearch("cat") } returns Ok(Unit)
        }
        val context = SearchActionsContext(searchUseCase, mockk(relaxed = true), mockk(relaxed = true))

        val state = with(SearchFor("cat")) { context.handle(SearchState()) }
            .toList()
            .fold(SearchState()) { current, mutation -> mutation.reduce(current) }

        assertFalse(state.isError)
        assertFalse(state.isLoading)
        assertTrue(state.clusterStates.isEmpty())
    }

    @Test
    fun `keeps loading state instead of flashing empty while uncached search is in flight`() = runTest {
        val cached = MutableStateFlow<List<MediaCollectionModel>>(emptyList())
        val refreshGate = CompletableDeferred<Unit>()
        val searchUseCase = mockk<SearchUseCase> {
            coEvery { addSearchToRecentSearches("cat") } returns Unit
            every { observeSearchResults("cat") } returns cached
            coEvery { refreshSearch("cat") } coAnswers {
                refreshGate.await()
                cached.value = listOf(MediaCollectionModel("2026-01-01", emptyList(), "1 January 2026"))
                Ok(Unit)
            }
        }
        val context = SearchActionsContext(searchUseCase, mockk(relaxed = true), mockk(relaxed = true))
        var state = SearchState()

        val collector = launch {
            with(SearchFor("cat")) { context.handle(SearchState()) }.collect {
                state = it.reduce(state)
            }
        }
        advanceTimeBy(500)
        runCurrent()

        assertTrue(state.isLoading)
        assertFalse(state.isError)

        refreshGate.complete(Unit)
        runCurrent()

        assertFalse(state.isLoading)
        assertFalse(state.isError)
        assertEquals(1, state.clusterStates.size)
        collector.cancel()
    }

    @Test
    fun `keeps cached results and shows toast when refresh fails offline`() = runTest {
        val cachedCluster = MediaCollectionModel("2026-01-01", emptyList(), "1 January 2026")
        val toaster = mockk<ToasterUseCase>(relaxed = true)
        val searchUseCase = mockk<SearchUseCase> {
            coEvery { addSearchToRecentSearches("cat") } returns Unit
            every { observeSearchResults("cat") } returns flowOf(listOf(cachedCluster))
            coEvery { refreshSearch("cat") } returns Err(RuntimeException("offline"))
        }
        val context = SearchActionsContext(searchUseCase, toaster, mockk(relaxed = true))

        val state = with(SearchFor("cat")) { context.handle(SearchState()) }
            .toList()
            .fold(SearchState()) { current, mutation -> mutation.reduce(current) }

        assertFalse(state.isError)
        assertFalse(state.isLoading)
        assertEquals(1, state.clusterStates.size)
        coVerify(exactly = 1) { toaster.show(any()) }
    }

    @Test
    fun `passes ocrOnly flag through to search use case and updates state`() = runTest {
        val searchUseCase = mockk<SearchUseCase> {
            coEvery { addSearchToRecentSearches("passport") } returns Unit
            every { observeSearchResults("passport", true) } returns flowOf(emptyList())
            coEvery { refreshSearch("passport", true) } returns Ok(Unit)
        }
        val context = SearchActionsContext(searchUseCase, mockk(relaxed = true), mockk(relaxed = true))

        val state = with(SearchFor("passport", ocrOnly = true)) { context.handle(SearchState()) }
            .toList()
            .fold(SearchState()) { current, mutation -> mutation.reduce(current) }

        assertTrue(state.ocrOnly)
        assertEquals("passport", state.query)
        coVerify { searchUseCase.refreshSearch("passport", true) }
    }
}
