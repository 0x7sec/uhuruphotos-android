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
package com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.extensions.awaitList
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetailsQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemSummaryQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.search.GetSearchResults
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.search.SearchQueries
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.service.http.response.RemoteMediaOcrCodec
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.service.http.response.toDbModel
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.model.SearchHitModel
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.SearchService
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.response.toSearchHits
import com.savvasdalkitsis.uhuruphotos.foundation.group.api.model.Group
import com.savvasdalkitsis.uhuruphotos.foundation.group.api.model.groupBy
import com.savvasdalkitsis.uhuruphotos.foundation.http.api.allPages
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.runCatchingWithLog
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.PlainTextPreferences
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.Preferences
import com.savvasdalkitsis.uhuruphotos.foundation.result.api.SimpleResult
import com.savvasdalkitsis.uhuruphotos.foundation.result.api.simple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

private const val SEARCH_CONTAINER_ID = "searchResult"
private const val OCR_QUERY_PREFIX = "ocr::"
private const val NO_TIMESTAMP = "No timestamp"
private const val DAY_LENGTH = 10

class SearchRepository @Inject constructor(
    private val searchService: SearchService,
    private val searchQueries: SearchQueries,
    private val remoteMediaItemSummaryQueries: RemoteMediaItemSummaryQueries,
    private val remoteMediaItemDetailsQueries: RemoteMediaItemDetailsQueries,
    @PlainTextPreferences
    private val preferences: Preferences,
) {

    private val suggestions = "searchSuggestions"

    private val recentSearches = "recentSearches"

    fun cacheKey(query: String, ocrOnly: Boolean = false): String =
        if (ocrOnly) "$OCR_QUERY_PREFIX$query" else query

    fun observeSearchResults(query: String, ocrOnly: Boolean = false): Flow<Group<String, GetSearchResults>> =
        searchQueries.getSearchResults(cacheKey(query, ocrOnly)).asFlow().mapToList(Dispatchers.IO).groupBy(
            GetSearchResults::date
        )
            .distinctUntilChanged()

    suspend fun getSearchResults(query: String, ocrOnly: Boolean = false): Group<String, GetSearchResults> =
        searchQueries.getSearchResults(cacheKey(query, ocrOnly)).awaitList().groupBy(GetSearchResults::date).let(::Group)

    suspend fun refreshSearch(query: String, ocrOnly: Boolean = false): SimpleResult {
        val key = cacheKey(query, ocrOnly)
        val localOcrHits = if (ocrOnly) findLocalOcrHits(query) else emptyList()
        if (localOcrHits.isNotEmpty()) {
            persistHits(key, localOcrHits)
        }
        return runCatchingWithLog {
            val responses = allPages { page ->
                searchService.search(
                    query = query,
                    page = page,
                    isDocument = if (ocrOnly) true else null,
                ).let { it.results to it.next }
            }
            val serverHits = responses.flatMap { it.toSearchHits() }
            val merged = mergeHits(serverHits, localOcrHits)
            persistHits(key, merged)
        }.simple()
    }

    private suspend fun findLocalOcrHits(query: String): List<SearchHitModel> =
        remoteMediaItemDetailsQueries.searchByOcr(query).awaitList().mapNotNull { row ->
            val decoded = RemoteMediaOcrCodec.decode(row.ocrData)
            if (decoded != null && decoded.fullText.contains(query, ignoreCase = true)) {
                SearchHitModel(
                    photoId = row.photoId,
                    date = normalizeDate(row.timestamp),
                    location = row.location,
                    summary = null,
                )
            } else {
                null
            }
        }

    private fun mergeHits(
        primary: List<SearchHitModel>,
        secondary: List<SearchHitModel>,
    ): List<SearchHitModel> {
        if (secondary.isEmpty()) return primary
        val seen = primary.mapTo(HashSet()) { it.photoId }
        return primary + secondary.filter { seen.add(it.photoId) }
    }

    private fun persistHits(key: String, hits: List<SearchHitModel>) {
        searchQueries.transaction {
            searchQueries.deleteForQuery(key)
            for (hit in hits) {
                hit.summary?.let { summary ->
                    remoteMediaItemSummaryQueries.insertIfMissing(summary.toDbModel(SEARCH_CONTAINER_ID))
                }
                searchQueries.addSearchResult(
                    id = null,
                    query = key,
                    date = hit.date,
                    location = hit.location,
                    photoId = hit.photoId,
                )
            }
        }
    }

    private fun normalizeDate(timestamp: String?): String {
        val trimmed = timestamp?.trim().orEmpty()
        return when {
            trimmed.isEmpty() || trimmed.equals(NO_TIMESTAMP, ignoreCase = true) -> NO_TIMESTAMP
            else -> trimmed.take(DAY_LENGTH)
        }
    }

    fun getSearchSuggestions(): Flow<List<String>> = preferences.observeStringSet(suggestions, emptySet())
        .map { it.toList() }

    suspend fun refreshSearchSuggestions() = runCatchingWithLog {
        preferences.setStringSet(
            suggestions,
            searchService.getSearchSuggestions().results
                .map(String::trim)
                .filter(String::isNotEmpty)
                .toSet()
        )
    }.simple()

    fun getRecentSearches(): Flow<List<String>> = preferences.observeStringSet(recentSearches, emptySet())
        .map { it.toList() }

    fun addSearchToRecentSearches(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val recent = preferences.getStringSet(recentSearches, emptySet())
        preferences.setStringSet(recentSearches, recent + trimmed)
    }

    fun removeFromRecentSearches(query: String) {
        val recent = preferences.getStringSet(recentSearches, emptySet())
        preferences.setStringSet(recentSearches, recent - query)
    }

    fun clearRecentSearchSuggestions() {
        preferences.setStringSet(recentSearches, emptySet())
    }
}
