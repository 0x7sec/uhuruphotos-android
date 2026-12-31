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
package com.savvasdalkitsis.uhuruphotos.feature.album.auto.domain.implementation.repository

import app.cash.sqldelight.adapter.primitive.IntColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.savvasdalkitsis.uhuruphotos.feature.album.auto.domain.implementation.service.http.AutoAlbumService
import com.savvasdalkitsis.uhuruphotos.feature.album.auto.domain.implementation.service.http.response.AutoAlbumResponseData
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.auto.AutoAlbumPeople
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.auto.AutoAlbums
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.user.UserAlbumAdditionQueue
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.user.UserAlbums
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.auth.Token
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.entities.media.DbRemoteMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.lightbox.LightboxDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.local.LocalMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaCollections
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemSummary
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaTrash
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.people.People
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.person.PersonPhotos
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.portfolio.Portfolio
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.portfolio.PortfolioItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.User
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.adapter.primitive.FloatColumnAdapter
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoAlbumRepositoryTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        Database.Schema.create(this)
    }
    private val database = Database(
        driver = driver,
        tokenAdapter = Token.Adapter(EnumColumnAdapter()),
        autoAlbumPeopleAdapter = AutoAlbumPeople.Adapter(IntColumnAdapter),
        autoAlbumsAdapter = AutoAlbums.Adapter(IntColumnAdapter, IntColumnAdapter),
        localMediaItemDetailsAdapter = LocalMediaItemDetails.Adapter(IntColumnAdapter, IntColumnAdapter, IntColumnAdapter, IntColumnAdapter, IntColumnAdapter),
        peopleAdapter = People.Adapter(IntColumnAdapter, IntColumnAdapter),
        personPhotosAdapter = PersonPhotos.Adapter(IntColumnAdapter),
        remoteMediaCollectionsAdapter = RemoteMediaCollections.Adapter(IntColumnAdapter, IntColumnAdapter),
        remoteMediaItemDetailsAdapter = RemoteMediaItemDetails.Adapter(IntColumnAdapter),
        remoteMediaItemSummaryAdapter = RemoteMediaItemSummary.Adapter(FloatColumnAdapter, IntColumnAdapter),
        remoteMediaTrashAdapter = RemoteMediaTrash.Adapter(FloatColumnAdapter, IntColumnAdapter),
        userAdapter = User.Adapter(IntColumnAdapter, IntColumnAdapter, FloatColumnAdapter, IntColumnAdapter, IntColumnAdapter, IntColumnAdapter, IntColumnAdapter),
        userAlbumsAdapter = UserAlbums.Adapter(IntColumnAdapter, IntColumnAdapter),
        portfolioAdapter = Portfolio.Adapter(IntColumnAdapter),
        portfolioItemsAdapter = PortfolioItems.Adapter(IntColumnAdapter),
        lightboxDetailsAdapter = LightboxDetails.Adapter(IntColumnAdapter, IntColumnAdapter),
        userAlbumAdditionQueueAdapter = UserAlbumAdditionQueue.Adapter(IntColumnAdapter),
    )
    private val adapter = Moshi.Builder().build().adapter(AutoAlbumResponseData::class.java)

    @After
    fun tearDown() {
        driver.close()
    }

    @Test
    fun `refreshing an auto album preserves existing cached photo details`() = runTest {
        database.remoteMediaItemDetailsQueries.insert(
            DbRemoteMediaItemDetails(
                imageHash = "hash-1",
                timestamp = "2026-05-01T10:00:00Z",
                captions = "sunset beach",
                location = "Lahore",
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
                rating = 3,
                peopleNames = "Alice",
                imagePath = "/photos/a.jpg",
                remoteId = "uuid-1",
                userCaption = "My custom caption",
                things = "CERTIFICATE",
                ocrData = """{"text":"Diploma","blocks":[]}""",
            )
        )
        val parsed = adapter.fromJson(
            """{
                "id": 7,
                "title": "Trip",
                "timestamp": "2026-05-01T10:00:00Z",
                "created_on": "2026-05-02T00:00:00Z",
                "favorited": false,
                "gps_lat": null,
                "gps_lon": null,
                "people": [],
                "photos": [
                    {"id": "uuid-1", "image_hash": "hash-1", "square_thumbnail": "/sq1.jpg", "exif_timestamp": "2026-05-01T10:00:00Z", "rating": 5, "video": false},
                    {"id": "uuid-2", "image_hash": "hash-2", "square_thumbnail": "/sq2.jpg", "exif_timestamp": "2026-05-01T11:00:00Z", "rating": 4, "video": true}
                ]
            }"""
        )!!
        val service = mockk<AutoAlbumService> {
            coEvery { getAutoAlbum("7") } returns parsed
        }
        val repository = AutoAlbumRepository(
            db = database,
            autoAlbumQueries = database.autoAlbumQueries,
            autoAlbumsQueries = database.autoAlbumsQueries,
            autoAlbumPeopleQueries = database.autoAlbumPeopleQueries,
            peopleQueries = database.peopleQueries,
            autoAlbumPhotosQueries = database.autoAlbumPhotosQueries,
            remoteMediaItemDetailsQueries = database.remoteMediaItemDetailsQueries,
            autoAlbumService = service,
        )

        val result = repository.refreshAutoAlbum(7)

        assertTrue(result.isOk)
        val existing = database.remoteMediaItemDetailsQueries.getMediaItem("uuid-1").executeAsOne()
        assertEquals("My custom caption", existing.userCaption)
        assertEquals("CERTIFICATE", existing.things)
        assertEquals("""{"text":"Diploma","blocks":[]}""", existing.ocrData)
        assertEquals("Lahore", existing.location)
        assertEquals("/photos/a.jpg", existing.imagePath)
        assertEquals("Alice", existing.peopleNames)
        assertEquals(5, existing.rating)

        val added = database.remoteMediaItemDetailsQueries.getMediaItem("uuid-2").executeAsOne()
        assertEquals("hash-2", added.imageHash)
        assertEquals(true, added.video)
        assertEquals(4, added.rating)
    }
}
