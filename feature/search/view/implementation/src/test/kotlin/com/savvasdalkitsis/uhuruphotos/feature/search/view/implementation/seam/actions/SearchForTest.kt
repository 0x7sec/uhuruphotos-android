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

import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaCollectionModel
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.api.usecase.SearchUseCase
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.seam.SearchActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.ui.state.SearchState
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchForTest {

    @Test
    fun `finishes a successful search with no results without showing an error`() = runTest {
        val searchUseCase = mockk<SearchUseCase> {
            coEvery { addSearchToRecentSearches("cat") } returns Unit
            every { searchFor("cat") } returns flowOf(Ok(emptyList()))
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
    fun `clears an earlier empty-result error when results arrive`() = runTest {
        val searchUseCase = mockk<SearchUseCase> {
            coEvery { addSearchToRecentSearches("cat") } returns Unit
            every { searchFor("cat") } returns flow {
                emit(Ok(emptyList()))
                delay(300)
                emit(Ok(listOf(MediaCollectionModel("2026-01-01", emptyList(), "1 January 2026"))))
            }
        }
        val context = SearchActionsContext(searchUseCase, mockk(relaxed = true), mockk(relaxed = true))

        val state = with(SearchFor("cat")) { context.handle(SearchState()) }
            .toList()
            .fold(SearchState()) { current, mutation -> mutation.reduce(current) }

        assertFalse(state.isError)
        assertFalse(state.isLoading)
        assertTrue(state.clusterStates.isNotEmpty())
    }
}
