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
package com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedUploadItemsQueriesTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        Database.Schema.create(this)
    }
    private val underTest = SharedUploadItemsQueries(driver)

    @After
    fun tearDown() {
        driver.close()
    }

    private fun item(id: Long, status: String = "QUEUED") = SharedUploadItems(
        id = id,
        displayName = "photo_$id.jpg",
        filePath = "/tmp/photo_$id.jpg",
        mimeType = "image/jpeg",
        size = 1024L,
        md5 = "0123456789abcdef0123456789abcdef",
        offset = 0L,
        completed = false,
        uploadId = "",
        status = status,
        error = null,
    )

    @Test
    fun `returns pending items in fifo order for negative ids`() {
        underTest.insert(item(-100L))
        underTest.insert(item(-101L))
        underTest.insert(item(-102L, status = "PROCESSING"))

        assertEquals(listOf(-100L, -101L), underTest.getPending().executeAsList().map { it.id })
        assertEquals(listOf(-100L, -101L, -102L), underTest.getAll().executeAsList().map { it.id })
    }

    @Test
    fun `persists upload progress, status, and deletes rows`() {
        underTest.insert(item(-10L))
        underTest.updateOffset(512L, -10L)
        underTest.updateUploadId("srv-upload-1", -10L)
        underTest.setCompleted(-10L)
        underTest.setStatus("PROCESSING", "indexing", -10L)

        val stored = underTest.get(-10L).executeAsOne()
        assertEquals(512L, stored.offset)
        assertEquals("srv-upload-1", stored.uploadId)
        assertTrue(stored.completed)
        assertEquals("PROCESSING", stored.status)
        assertEquals("indexing", stored.error)

        underTest.delete(-10L)
        assertNull(underTest.get(-10L).executeAsOneOrNull())
    }
}
