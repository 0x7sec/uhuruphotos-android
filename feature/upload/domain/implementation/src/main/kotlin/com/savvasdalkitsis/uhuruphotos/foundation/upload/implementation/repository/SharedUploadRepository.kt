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
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.extensions.awaitList
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.extensions.awaitSingleOrNull
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload.SharedUploadItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload.SharedUploadItemsQueries
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SharedUploadRepository @Inject constructor(
    private val sharedUploadItemsQueries: SharedUploadItemsQueries,
    @ApplicationContext private val context: Context,
) {
    private val lastGeneratedId = AtomicLong(0L)

    fun nextId(): Long {
        while (true) {
            val previous = lastGeneratedId.get()
            val candidate = -maxOf(System.currentTimeMillis(), -previous + 1L)
            if (lastGeneratedId.compareAndSet(previous, candidate)) {
                return candidate
            }
        }
    }

    fun stagingDir(): File = File(context.filesDir, STAGING_DIR_NAME).apply { mkdirs() }

    fun insert(item: SharedUploadItems) {
        sharedUploadItemsQueries.insert(item)
    }

    suspend fun get(id: Long): SharedUploadItems? =
        sharedUploadItemsQueries.get(id).awaitSingleOrNull()

    suspend fun getPending(): List<SharedUploadItem> =
        sharedUploadItemsQueries.getPending().awaitList().map { it.toDomain() }

    fun observeAll(): Flow<List<SharedUploadItem>> = sharedUploadItemsQueries.getAll()
        .asFlow()
        .mapToList(Dispatchers.IO)
        .map { rows -> rows.map { it.toDomain() } }
        .distinctUntilChanged()

    fun updateOffset(id: Long, offset: Long) {
        sharedUploadItemsQueries.updateOffset(offset, id)
    }

    fun updateUploadId(id: Long, uploadId: String) {
        sharedUploadItemsQueries.updateUploadId(uploadId, id)
    }

    fun setCompleted(id: Long) {
        sharedUploadItemsQueries.setCompleted(id)
    }

    fun setStatus(id: Long, status: SharedUploadStatus, error: String? = null) {
        sharedUploadItemsQueries.setStatus(status.name, error, id)
    }

    fun delete(id: Long) {
        val row = sharedUploadItemsQueries.get(id).executeAsOneOrNull()
        sharedUploadItemsQueries.delete(id)
        row?.filePath?.let(::deleteStagedFile)
    }

    fun deleteStagedFile(filePath: String) {
        runCatching {
            val file = File(filePath)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun cleanupOrphanedFiles() {
        val dir = File(context.filesDir, STAGING_DIR_NAME)
        if (!dir.exists()) return
        val referenced = sharedUploadItemsQueries.getAll()
            .executeAsList()
            .map { File(it.filePath).canonicalPath }
            .toSet()
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.canonicalPath !in referenced) {
                file.delete()
            }
        }
    }

    private fun SharedUploadItems.toDomain() = SharedUploadItem(
        id = id,
        displayName = displayName,
        filePath = filePath,
        mimeType = mimeType,
        size = size,
        md5 = md5,
        status = runCatching { SharedUploadStatus.valueOf(status) }.getOrDefault(SharedUploadStatus.QUEUED),
        error = error,
    )

    companion object {
        const val STAGING_DIR_NAME = "shared_uploads"
    }
}
