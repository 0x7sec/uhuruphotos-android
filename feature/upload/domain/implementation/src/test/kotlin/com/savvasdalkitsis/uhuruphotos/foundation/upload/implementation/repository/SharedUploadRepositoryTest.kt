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
package com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.repository

import android.content.Context
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload.SharedUploadItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload.SharedUploadItemsQueries
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SharedUploadRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        Database.Schema.create(this)
    }
    private val queries = SharedUploadItemsQueries(driver)

    private fun repository(): SharedUploadRepository {
        val filesDir = tempFolder.newFolder("files")
        val context: Context = mockk { every { this@mockk.filesDir } returns filesDir }
        return SharedUploadRepository(queries, context)
    }

    @After
    fun tearDown() {
        driver.close()
    }

    @Test
    fun `generates strictly decreasing negative ids`() {
        val repo = repository()
        val first = repo.nextId()
        val second = repo.nextId()

        assertTrue(first < 0L)
        assertTrue(second < first)
    }

    @Test
    fun `deletes staged file on row delete and cleans unreferenced orphan files`() = runTest {
        val repo = repository()
        val stagingDir = repo.stagingDir()
        val kept = File(stagingDir, "1_kept.jpg").apply { writeText("a") }
        val orphan = File(stagingDir, "2_orphan.jpg").apply { writeText("b") }
        val id = repo.nextId()
        repo.insert(
            SharedUploadItems(
                id = id,
                displayName = "kept.jpg",
                filePath = kept.absolutePath,
                mimeType = "image/jpeg",
                size = 1L,
                md5 = "0123456789abcdef0123456789abcdef",
                offset = 0L,
                completed = false,
                uploadId = "",
                status = "QUEUED",
                error = null,
            )
        )

        repo.cleanupOrphanedFiles()

        assertTrue(kept.exists())
        assertFalse(orphan.exists())

        repo.delete(id)

        assertNull(repo.get(id))
        assertFalse(kept.exists())
    }
}
