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
package com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.extensions

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.auto.AutoAlbumPeople
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.auto.AutoAlbums
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.user.UserAlbumAdditionQueue
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.album.user.UserAlbums
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.auth.Token
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.lightbox.LightboxDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.download.DownloadingMediaItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.local.LocalMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaCollections
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaItemSummary
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.remote.RemoteMediaTrash
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload.SharedUploadItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload.UploadingMediaItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.people.People
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.person.PersonPhotos
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.portfolio.Portfolio
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.portfolio.PortfolioItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.User
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseExtensionsTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        Database.Schema.create(this)
    }
    private val int = object : ColumnAdapter<Int, Long> {
        override fun decode(databaseValue: Long) = databaseValue.toInt()
        override fun encode(value: Int) = value.toLong()
    }
    private val float = object : ColumnAdapter<Float, Double> {
        override fun decode(databaseValue: Double) = databaseValue.toFloat()
        override fun encode(value: Float) = value.toDouble()
    }
    private val database = Database(
        driver = driver,
        tokenAdapter = Token.Adapter(EnumColumnAdapter()),
        autoAlbumPeopleAdapter = AutoAlbumPeople.Adapter(int),
        autoAlbumsAdapter = AutoAlbums.Adapter(int, int),
        localMediaItemDetailsAdapter = LocalMediaItemDetails.Adapter(int, int, int, int, int),
        peopleAdapter = People.Adapter(int, int),
        personPhotosAdapter = PersonPhotos.Adapter(int),
        remoteMediaCollectionsAdapter = RemoteMediaCollections.Adapter(int, int),
        remoteMediaItemDetailsAdapter = RemoteMediaItemDetails.Adapter(int),
        remoteMediaItemSummaryAdapter = RemoteMediaItemSummary.Adapter(float, int),
        remoteMediaTrashAdapter = RemoteMediaTrash.Adapter(float, int),
        userAdapter = User.Adapter(int, int, float, int, int, int, int),
        userAlbumsAdapter = UserAlbums.Adapter(int, int),
        portfolioAdapter = Portfolio.Adapter(int),
        portfolioItemsAdapter = PortfolioItems.Adapter(int),
        lightboxDetailsAdapter = LightboxDetails.Adapter(int, int),
        userAlbumAdditionQueueAdapter = UserAlbumAdditionQueue.Adapter(int),
    )

    @After
    fun tearDown() {
        driver.close()
    }

    @Test
    fun `clears upload queues, portfolio items, and lightbox details`() {
        database.portfolioItemsQueries.insert(1L, 2)
        database.sharedUploadItemsQueries.insert(sharedUpload())
        database.uploadingMediaItemsQueries.insert(UploadingMediaItems(3L, "content://3", 0L, false, ""))
        database.processingMediaItemsQueries.insert(4L)
        database.downloadingMediaItemsQueries.insert(DownloadingMediaItems("5", 6L))
        database.lightboxDetailsQueries.touch("md5")
        database.userAlbumAdditionQueueQueries.insert(7, "media")
        database.newUserAlbumAdditionQueueQueries.insert("album", "media")

        database.clearAllUserLinkedTables()

        assertTrue(database.portfolioItemsQueries.all().executeAsList().isEmpty())
        assertTrue(database.sharedUploadItemsQueries.getAll().executeAsList().isEmpty())
        assertTrue(database.uploadingMediaItemsQueries.getAll().executeAsList().isEmpty())
        assertTrue(database.processingMediaItemsQueries.getAll().executeAsList().isEmpty())
        assertTrue(database.downloadingMediaItemsQueries.getAll().executeAsList().isEmpty())
        assertTrue(database.lightboxDetailsQueries.get("md5").executeAsOneOrNull() == null)
        assertTrue(database.userAlbumAdditionQueueQueries.getQueueFor(7).executeAsList().isEmpty())
        assertTrue(count("newUserAlbumAdditionQueue") == 0L)
    }

    @Test
    fun `keeps local-only media when clearing user-linked tables`() {
        database.localMediaItemDetailsQueries.insert(LocalMediaItemDetails(
            id = 1L,
            displayName = "local.jpg",
            dateTaken = "2026-01-01",
            bucketId = 2,
            bucketName = "Camera",
            width = 10,
            height = 10,
            size = 10,
            contentUri = "content://local",
            md5 = "md5",
            video = false,
            duration = null,
            latLon = null,
            fallbackColor = null,
            path = "/local.jpg",
            orientation = null,
            thumbnailPath = null,
        ))

        database.clearAllUserLinkedTables()

        assertEquals(1, database.localMediaItemDetailsQueries.getItems().executeAsList().size)
    }

    private fun count(table: String): Long = driver.executeQuery(
        identifier = null,
        sql = "SELECT COUNT(*) FROM $table",
        mapper = { cursor ->
            cursor.next()
            app.cash.sqldelight.db.QueryResult.Value(cursor.getLong(0) ?: 0L)
        },
        parameters = 0,
    ).value

    private fun sharedUpload() = SharedUploadItems(
        id = -1L,
        displayName = "shared.jpg",
        filePath = "/shared.jpg",
        mimeType = "image/jpeg",
        size = 10L,
        md5 = "md5",
        offset = 0L,
        completed = false,
        uploadId = "",
        status = "QUEUED",
        error = null,
    )
}
