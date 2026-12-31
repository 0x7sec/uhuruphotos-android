/*
Copyright 2023 Savvas Dalkitsis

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

import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.toCluster
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.seam.SearchActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.seam.SearchMutation.DisplaySearchResults
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.seam.SearchMutation.Loading
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.seam.SearchMutation.SetQuery
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.seam.SearchMutation.ShowErrorScreen
import com.savvasdalkitsis.uhuruphotos.feature.search.view.implementation.ui.state.SearchState
import com.savvasdalkitsis.uhuruphotos.foundation.result.api.SimpleResult
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Mutation
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.error_searching

private sealed interface SearchRefreshStatus {
    data object InFlight : SearchRefreshStatus
    data class Completed(val result: SimpleResult) : SearchRefreshStatus
}

data class SearchFor(
    val query: String,
    val ocrOnly: Boolean = false,
) : SearchAction() {
    override fun SearchActionsContext.handle(
        state: SearchState
    ): Flow<Mutation<SearchState>> = flow {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@flow
        claimActiveSearch(currentCoroutineContext()[Job])
        emit(Loading)
        emit(SetQuery(trimmed, ocrOnly))
        searchUseCase.addSearchToRecentSearches(trimmed)
        val refreshStatus = flow {
            emit(SearchRefreshStatus.InFlight)
            emit(SearchRefreshStatus.Completed(searchUseCase.refreshSearch(trimmed, ocrOnly)))
        }
        var showedErrorToast = false
        emitAll(
            combine(
                searchUseCase.observeSearchResults(trimmed, ocrOnly),
                refreshStatus,
            ) { results, status ->
                val clusters = results.map { it.toCluster() }
                when (status) {
                    SearchRefreshStatus.InFlight -> when {
                        clusters.isNotEmpty() -> DisplaySearchResults(clusters)
                        else -> Loading
                    }
                    is SearchRefreshStatus.Completed -> when {
                        status.result.isOk -> DisplaySearchResults(clusters)
                        clusters.isNotEmpty() -> {
                            if (!showedErrorToast) {
                                showedErrorToast = true
                                toaster.show(string.error_searching)
                            }
                            DisplaySearchResults(clusters)
                        }
                        else -> ShowErrorScreen
                    }
                }
            }.cancellable().mapNotNull { it }
        )
    }
}
