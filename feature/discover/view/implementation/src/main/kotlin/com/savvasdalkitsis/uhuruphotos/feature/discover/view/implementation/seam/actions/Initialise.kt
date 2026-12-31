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
package com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.actions

import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.people.People
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.ChangeMapPoints
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.ChangeMapViewport
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.api.model.FeedFetchTypeModel
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.LatLon
import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.MapViewportFitter
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.DisableSearch
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.EnableSearch
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.HideSuggestions
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.ResetSearchQuery
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.ShowPeople
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.ShowPeopleUpsell
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.ShowSearchSuggestions
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.seam.DiscoverMutation.UpdateLatestQuery
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.AutoAlbumSearchSuggestionState
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.DiscoverState
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.PersonSearchSuggestionState
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.RecentSearchSuggestionState
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.ServerSearchSuggestionState
import com.savvasdalkitsis.uhuruphotos.feature.discover.view.implementation.ui.state.UserAlbumSearchSuggestionState
import com.savvasdalkitsis.uhuruphotos.feature.people.view.api.ui.state.toPerson
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.flow
import com.savvasdalkitsis.uhuruphotos.foundation.coroutines.api.onErrors
import com.savvasdalkitsis.uhuruphotos.foundation.coroutines.api.onErrorsIgnore
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.andThen
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.search.SearchSuggestion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.error_refreshing_people
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
data object Initialise : DiscoverAction() {
    override fun DiscoverActionsContext.handle(
        state: DiscoverState
    ) = merge(
        resetPendingSearch(state),
        showLibrary(),
        showHeatMap(),
        showFeedDisplay(),
        showServerSearchSuggestion(),
        showPeopleSuggestion(),
        showSearchSuggestions()
    )

    private fun DiscoverActionsContext.resetPendingSearch(
        state: DiscoverState,
    ) = flow<DiscoverMutation> {
        if (consumeSearchResetPending()) {
            changeQuery("")
            if (state.latestQuery.isNotEmpty()) {
                emit(ResetSearchQuery(UUID.randomUUID().toString()))
            }
        }
    }

    private fun DiscoverActionsContext.showHeatMap() = combine(
        heatMapUseCase.observeViewport(),
        feedUseCase.observeFeed(FeedFetchTypeModel.ALL)
            .map { collections ->
                collections.flatMap { it.mediaItems }
                    .mapNotNull { item -> item.latLng?.let { (lat, lon) -> LatLon(lat, lon) } }
            }
            .distinctUntilChanged(),
    ) { savedViewport, points ->
        val effectiveViewport = MapViewportFitter.fitViewport(
            points = points,
            widthDp = 360f,
            heightDp = 180f,
            paddingDp = 24f,
        ) ?: savedViewport
        ChangeMapViewport(effectiveViewport) andThen ChangeMapPoints(points)
    }

    private fun DiscoverActionsContext.showSearchSuggestions() = welcomeUseCase.flow(
        withRemoteAccess = merge(
            flowOf(EnableSearch),
            combine(
                searchSuggestions(),
                queryFilter,
            ) { suggestions, query ->
                suggestions.filterQuery(query)
            }.map(::ShowSearchSuggestions)
        ),
        withoutRemoteAccess = flowOf(
            DisableSearch andThen ShowSearchSuggestions(emptyList()) andThen UpdateLatestQuery("")
        ),
    )

    private fun DiscoverActionsContext.searchSuggestions() = combine(
        searchUseCase.getRecentTextSearches()
            .onStart { emit(emptyList()) }
            .toSuggestion(::RecentSearchSuggestionState),
        peopleUseCase.observePeopleByName()
            .toPeople(this)
            .onStart { emit(emptyList()) }
            .toSuggestion(::PersonSearchSuggestionState),
        userAlbumsUseCase.observeUserAlbums()
            .onStart { emit(emptyList()) }
            .toSuggestion(::UserAlbumSearchSuggestionState),
        autoAlbumsUseCase.observeAutoAlbums()
            .onStart { emit(emptyList()) }
            .toSuggestion(::AutoAlbumSearchSuggestionState),
        searchUseCase.getSearchSuggestions()
            .onStart { emit(emptyList()) }
            .toSuggestion(::ServerSearchSuggestionState),
    ) { suggestions -> suggestions.flatMap { it } }

    private fun <T> Flow<List<T>>.toSuggestion(mapper: (T) -> SearchSuggestion) = map {
        it.map(mapper)
    }

    private fun DiscoverActionsContext.showPeopleSuggestion() = welcomeUseCase.flow(
        withRemoteAccess = peopleUseCase.observePeopleByPhotoCount()
            .onErrors {
                toaster.show(string.error_refreshing_people)
            }
            .toPeople(this)
            .map { it.take(10) }
            .map { ShowPeople(it) andThen ShowPeopleUpsell(false) },
        withoutRemoteAccess = observeShowPeopleUpsell()
            .map { ShowPeople(emptyList()) andThen ShowPeopleUpsell(it) },
    )

    private fun DiscoverActionsContext.showServerSearchSuggestion() = welcomeUseCase.flow(
        withRemoteAccess = settingsUIUseCase.observeSearchSuggestionsEnabledMode().flatMapLatest { enabled ->
            if (enabled)
                searchUseCase.getRandomSearchSuggestion()
                    .map(DiscoverMutation::ShowSearchSuggestion)
            else
                flowOf(HideSuggestions)
        },
        withoutRemoteAccess = flowOf(HideSuggestions),
    )

    private fun DiscoverActionsContext.showLibrary() = settingsUIUseCase.observeShowLibrary()
        .map(DiscoverMutation::ShowLibrary)

    private fun DiscoverActionsContext.showFeedDisplay() = feedUseCase
        .observeFeedDisplay()
        .distinctUntilChanged()
        .map(DiscoverMutation::ChangeFeedDisplay)

    private fun Flow<List<People>>.toPeople(context: DiscoverActionsContext) = mapNotNull { people ->
        val serverUrl = context.serverUseCase.getActiveServerUrl() ?: context.serverUseCase.getServerUrl()
        serverUrl?.let { urlBase ->
            people.map {
                it.toPerson { url -> "$urlBase$url" }
            }
        }
    }

    private fun List<SearchSuggestion>.filterQuery(query: String): List<SearchSuggestion> = when {
        query.isBlank() -> this
        else -> filter { it.filterable.contains(query, ignoreCase = true) }
    }
}
