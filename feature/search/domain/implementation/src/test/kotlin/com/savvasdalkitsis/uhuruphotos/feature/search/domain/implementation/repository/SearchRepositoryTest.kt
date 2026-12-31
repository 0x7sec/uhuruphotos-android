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
package com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.repository

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetailsQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemSummary
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemSummaryQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.search.SearchQueries
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.service.http.response.RemoteMediaItemSummaryResponse
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.SearchService
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.response.SearchResponse
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.response.SearchResultsResponseData
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.Preferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRepositoryTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        Database.Schema.create(this)
    }
    private val ratingAdapter = object : ColumnAdapter<Int, Long> {
        override fun decode(databaseValue: Long) = databaseValue.toInt()
        override fun encode(value: Int) = value.toLong()
    }
    private val summaryAdapter = RemoteMediaItemSummary.Adapter(
        aspectRatioAdapter = object : ColumnAdapter<Float, Double> {
            override fun decode(databaseValue: Double) = databaseValue.toFloat()
            override fun encode(value: Float) = value.toDouble()
        },
        ratingAdapter = ratingAdapter,
    )
    private val searchQueries = SearchQueries(driver, summaryAdapter)
    private val summaryQueries = RemoteMediaItemSummaryQueries(driver, summaryAdapter)
    private val detailsQueries = RemoteMediaItemDetailsQueries(driver, RemoteMediaItemDetails.Adapter(ratingAdapter))
    private val searchService = mockk<SearchService>()
    private val preferences = mockk<Preferences>(relaxed = true)
    private val repository = SearchRepository(searchService, searchQueries, summaryQueries, detailsQueries, preferences)

    @After
    fun tearDown() {
        driver.close()
    }

    @Test
    fun `refresh replaces only the requested query results`() = runTest {
        insert("cat", "old-cat")
        insert("cat", "old-cat-2")
        insert("dog", "old-dog")
        coEvery { searchService.search("cat", 1) } returns SearchResultsResponseData(
            listOf(SearchResponse(id = "new-cat", date = "2026-01-01T10:00:00Z")),
        )

        repository.refreshSearch("cat")

        assertEquals(listOf("new-cat"), searchQueries.getSearchResults("cat").executeAsList().map { it.summaryId })
        assertEquals(listOf("old-dog"), searchQueries.getSearchResults("dog").executeAsList().map { it.summaryId })
    }

    @Test
    fun `refresh removes all old results when the response is empty`() = runTest {
        insert("cat", "old-cat")
        insert("dog", "old-dog")
        coEvery { searchService.search("cat", 1) } returns SearchResultsResponseData(emptyList())

        repository.refreshSearch("cat")

        assertEquals(emptyList<String>(), searchQueries.getSearchResults("cat").executeAsList().map { it.summaryId })
        assertEquals(listOf("old-dog"), searchQueries.getSearchResults("dog").executeAsList().map { it.summaryId })
    }

    @Test
    fun `refresh follows pagination and persists missing summary metadata including rating`() = runTest {
        coEvery { searchService.search("cat", 1) } returns SearchResultsResponseData(
            results = listOf(
                SearchResponse(
                    date = "2026-01-02",
                    location = "Rome",
                    items = listOf(
                        RemoteMediaItemSummaryResponse(
                            id = "uuid-1",
                            imageHash = "md5-1",
                            date = "2026-01-02T10:00:00Z",
                            type = "video",
                            rating = 5,
                            aspectRatio = 1.5f,
                            lat = "41.9",
                            lon = "12.5",
                        )
                    ),
                )
            ),
            next = "https://server/api/photos/searchlist/?search=cat&page=2",
        )
        coEvery { searchService.search("cat", 2) } returns SearchResultsResponseData(
            results = listOf(
                SearchResponse(
                    id = "uuid-2",
                    imageHash = "md5-2",
                    date = "No timestamp",
                    type = "image",
                    rating = 4,
                )
            ),
            next = null,
        )

        repository.refreshSearch("cat")

        val rows = searchQueries.getSearchResults("cat").executeAsList()
        assertEquals(listOf("uuid-1", "uuid-2"), rows.map { it.summaryId })
        assertEquals(listOf("md5-1", "md5-2"), rows.map { it.photoHash })
        assertEquals(listOf("video", "image"), rows.map { it.type })
        assertEquals(listOf(5, 4), rows.map { it.rating })
    }

    @Test
    fun `ignores blank recent searches and trims whitespace`() {
        every { preferences.getStringSet("recentSearches", emptySet()) } returns emptySet()

        repository.addSearchToRecentSearches("   ")
        verify(exactly = 0) { preferences.setStringSet("recentSearches", any()) }

        repository.addSearchToRecentSearches("  cat  ")
        verify(exactly = 1) { preferences.setStringSet("recentSearches", setOf("cat")) }
    }

    @Test
    fun `ocr search queries documents on server, merges verified local ocr hits, and ignores json keys`() = runTest {
        detailsQueries.insert(
            RemoteMediaItemDetails(
                imageHash = "local-doc-hash",
                timestamp = "2026-03-10T10:00:00Z",
                captions = null,
                location = "Office",
                thumbnailUrl = null,
                thumbnailHeight = null,
                thumbnailWidth = null,
                bigThumbnailUrl = null,
                smallThumbnailUrl = null,
                squareThumbnailUrl = null,
                bigSquareThumbnailUrl = null,
                smallSquareThumbnailUrl = null,
                tinySquareThumbnailUrl = null,
                video = false,
                rating = 0,
                peopleNames = null,
                imagePath = null,
                remoteId = "local-doc",
                userCaption = null,
                things = null,
                ocrData = """{"text":"Invoice #9001 due soon","blocks":[]}""",
            )
        )
        detailsQueries.insert(
            RemoteMediaItemDetails(
                imageHash = "false-hit-hash",
                timestamp = "2026-03-11T10:00:00Z",
                captions = null,
                location = null,
                thumbnailUrl = null,
                thumbnailHeight = null,
                thumbnailWidth = null,
                bigThumbnailUrl = null,
                smallThumbnailUrl = null,
                squareThumbnailUrl = null,
                bigSquareThumbnailUrl = null,
                smallSquareThumbnailUrl = null,
                tinySquareThumbnailUrl = null,
                video = false,
                rating = 0,
                peopleNames = null,
                imagePath = null,
                remoteId = "false-hit",
                userCaption = null,
                things = null,
                ocrData = """{"text":"Unrelated sunset","blocks":[]}""",
            )
        )
        coEvery { searchService.search("invoice", 1, true) } returns SearchResultsResponseData(
            listOf(SearchResponse(id = "server-doc", date = "2026-03-12T08:00:00Z")),
        )
        coEvery { searchService.search("blocks", 1, true) } returns SearchResultsResponseData(emptyList())

        repository.refreshSearch("invoice", ocrOnly = true)
        val ocrIds = searchQueries.getSearchResults(repository.cacheKey("invoice", ocrOnly = true))
            .executeAsList()
            .map { it.summaryId }

        assertEquals(listOf("server-doc", "local-doc"), ocrIds)
        assertEquals(emptyList<String>(), searchQueries.getSearchResults("invoice").executeAsList().map { it.summaryId })

        repository.refreshSearch("blocks", ocrOnly = true)
        val jsonKeyIds = searchQueries.getSearchResults(repository.cacheKey("blocks", ocrOnly = true))
            .executeAsList()
            .map { it.summaryId }
        assertEquals(emptyList<String>(), jsonKeyIds)
    }

    private fun insert(query: String, id: String) {
        searchQueries.addSearchResult(null, query, "2025-01-01", null, id)
    }
}
