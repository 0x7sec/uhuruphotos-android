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
package com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.repository

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.Query
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.auto.AutoAlbumPhotosQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.user.UserAlbumPhotosQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetailsQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemSummary
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemSummaryQueries
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaTrashQueries
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.service.http.RemoteMediaService
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.service.http.request.RemoteMediaSaveCaptionRequestData
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.implementation.service.http.response.RemoteMediaSaveCaptionResponseData
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class RemoteMediaRepositoryTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply { Database.Schema.create(this) }
    private val autoAlbumPhotos = AutoAlbumPhotosQueries(driver)
    private val userAlbumPhotos = UserAlbumPhotosQueries(driver)
    private val ratings = object : ColumnAdapter<Int, Long> {
        override fun decode(databaseValue: Long) = databaseValue.toInt()
        override fun encode(value: Int) = value.toLong()
    }
    private val ratios = object : ColumnAdapter<Float, Double> {
        override fun decode(databaseValue: Double) = databaseValue.toFloat()
        override fun encode(value: Float) = value.toDouble()
    }
    private val summaries = RemoteMediaItemSummaryQueries(driver, RemoteMediaItemSummary.Adapter(ratios, ratings))
    private val detailQueries = RemoteMediaItemDetailsQueries(driver, RemoteMediaItemDetails.Adapter(ratings))
    private val remoteMediaService: RemoteMediaService = mockk()
    private val underTest = RemoteMediaRepository(
        remoteMediaCollectionsQueries = mockk(),
        remoteMediaItemDetailsQueries = detailQueries,
        remoteMediaItemSummaryQueries = summaries,
        remoteMediaService = remoteMediaService,
        remoteMediaTrashQueries = RemoteMediaTrashQueries(driver, mockk()),
        lightboxDetailsQueries = mockk(),
        autoAlbumPhotosQueries = autoAlbumPhotos,
        userAlbumPhotosQueries = userAlbumPhotos,
    )

    private fun hashesIn(table: String): List<String> = driver.executeQuery(
        identifier = null,
        sql = "SELECT imageHash FROM $table ORDER BY imageHash",
        mapper = { cursor ->
            QueryResult.Value(buildList { while (cursor.next().value) add(cursor.getString(0)!!) })
        },
        parameters = 0,
    ).value

    private fun summary(rating: Int) =
        RemoteMediaItemSummary("photo", null, "url", null, null, null, null, null, null, rating, null, null, "day")

    private fun details(rating: Int) = RemoteMediaItemDetails(
        "hash", null, null, null, null, null, null, null, null, null, null, null, null, false, rating, null, null, "photo", null, null, null,
    )

    @Test
    fun `saving details with an unchanged rating does not wake up the feed`() {
        summaries.insert(summary(rating = 3))
        var notifications = 0
        driver.addListener("remoteMediaItemSummary", listener = Query.Listener { notifications++ })

        underTest.insertMediaItem(details(rating = 3))

        assertEquals(0, notifications)
    }

    @Test
    fun `saving details with a new rating updates the summary`() {
        summaries.insert(summary(rating = 3))

        underTest.insertMediaItem(details(rating = 5))

        assertEquals(5, summaries.get("photo").executeAsOne().rating)
    }

    @Test
    fun `removes a deleted item from the event albums it was in`() {
        autoAlbumPhotos.insert("deleted", "1")
        autoAlbumPhotos.insert("kept", "1")

        underTest.deleteMediaItem("deleted")

        assertEquals(listOf("kept"), hashesIn("autoAlbumPhotos"))
    }

    @Test
    fun `removes a deleted item from the user albums it was in`() {
        userAlbumPhotos.insert("deleted", "1")
        userAlbumPhotos.insert("kept", "2")

        underTest.deleteMediaItem("deleted")

        assertEquals(listOf("kept"), hashesIn("userAlbumPhotos"))
    }

    @Test
    fun `observes all remote media summaries`() = runTest {
        val item = summary(rating = 4)
        summaries.insert(item)

        assertEquals(listOf(item), underTest.observeAllRemoteMediaSummaries().first())
    }

    @Test
    fun `saves caption via API using image hash and updates local remoteMediaItemDetails`() = runTest {
        detailQueries.insert(details(rating = 0))
        coEvery {
            remoteMediaService.saveCaption(RemoteMediaSaveCaptionRequestData("hash", "Diploma scan"))
        } returns Response.success(RemoteMediaSaveCaptionResponseData(status = true))

        val result = underTest.saveCaption("photo", "  Diploma scan  ")

        assertTrue(result.isOk)
        assertEquals("Diploma scan", detailQueries.getMediaItem("photo").executeAsOne().userCaption)
        coVerify { remoteMediaService.saveCaption(RemoteMediaSaveCaptionRequestData("hash", "Diploma scan")) }
    }
}
