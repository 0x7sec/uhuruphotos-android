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
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemSummary
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.search.SearchQueries
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.SearchService
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.response.SearchResponse
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.response.SearchResultsResponseData
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRepositoryTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        Database.Schema.create(this)
    }
    private val searchQueries = SearchQueries(driver, RemoteMediaItemSummary.Adapter(
        aspectRatioAdapter = object : ColumnAdapter<Float, Double> {
            override fun decode(databaseValue: Double) = databaseValue.toFloat()
            override fun encode(value: Float) = value.toDouble()
        },
        ratingAdapter = object : ColumnAdapter<Int, Long> {
            override fun decode(databaseValue: Long) = databaseValue.toInt()
            override fun encode(value: Int) = value.toLong()
        },
    ))
    private val searchService = mockk<SearchService>()
    private val repository = SearchRepository(searchService, searchQueries, mockk(relaxed = true))

    @After
    fun tearDown() {
        driver.close()
    }

    @Test
    fun `refresh replaces only the requested query results`() = runTest {
        insert("cat", "old-cat")
        insert("cat", "old-cat-2")
        insert("dog", "old-dog")
        coEvery { searchService.search("cat") } returns SearchResultsResponseData(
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
        coEvery { searchService.search("cat") } returns SearchResultsResponseData(emptyList())

        repository.refreshSearch("cat")

        assertEquals(emptyList<String>(), searchQueries.getSearchResults("cat").executeAsList().map { it.summaryId })
        assertEquals(listOf("old-dog"), searchQueries.getSearchResults("dog").executeAsList().map { it.summaryId })
    }

    private fun insert(query: String, id: String) {
        searchQueries.addSearchResult(null, query, "2025-01-01", null, id)
    }
}
