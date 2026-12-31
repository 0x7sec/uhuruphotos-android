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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileUploadTaskModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileUploadTaskStatus
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.CopypartyPathEncoder
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response.StagedFileUploadRecord
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FilesUploadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contentResolver: ContentResolver,
    moshi: Moshi,
) {
    private val adapter = moshi.adapter(StagedFileUploadRecord::class.java)
    private val activeTasks = MutableStateFlow<List<FileUploadTaskModel>>(emptyList())
    private val completedEvents = MutableSharedFlow<Long>(extraBufferCapacity = 8)

    init {
        refreshActiveList()
    }

    fun observeActiveUploads(): Flow<List<FileUploadTaskModel>> = activeTasks.asStateFlow()

    fun observeUploadsCompleted(): Flow<Long> = completedEvents.asSharedFlow()

    fun stageUri(
        userRoot: String,
        targetRelativePath: String,
        uriString: String,
    ): StagedFileUploadRecord {
        val uri = Uri.parse(uriString)
        val rawName = resolveDisplayName(uri)
        val safeName = CopypartyPathEncoder.sanitizeSingleName(rawName)
            .ifEmpty { "file_${System.currentTimeMillis()}" }
        val id = UUID.randomUUID().toString()
        val dir = stagingDir()
        val dataFile = File(dir, "$id.bin")
        val size = copyUriToFile(uri, dataFile)
        val record = StagedFileUploadRecord(
            id = id,
            userRoot = userRoot,
            targetRelativePath = CopypartyPathEncoder.normalizeRelativePath(targetRelativePath),
            fileName = safeName,
            filePath = dataFile.absolutePath,
            sizeBytes = size,
            lastModifiedSeconds = System.currentTimeMillis() / 1000L,
        )
        writeMetadata(dir, record)
        activeTasks.update { current ->
            current + FileUploadTaskModel(
                id = record.id,
                fileName = record.fileName,
                targetRelativePath = record.targetRelativePath,
                progressPercent = 0f,
                status = FileUploadTaskStatus.QUEUED,
            )
        }
        return record
    }

    fun getPendingRecords(): List<StagedFileUploadRecord> {
        val dir = stagingDir()
        return dir.listFiles { file -> file.name.endsWith(META_SUFFIX) }
            .orEmpty()
            .sortedBy { it.lastModified() }
            .mapNotNull { file ->
                runCatching { adapter.fromJson(file.readText()) }.getOrNull()
            }
    }

    fun updateProgress(id: String, percent: Float) {
        activeTasks.update { list ->
            list.map {
                if (it.id == id) {
                    it.copy(
                        progressPercent = percent.coerceIn(0f, 1f),
                        status = FileUploadTaskStatus.UPLOADING,
                    )
                } else {
                    it
                }
            }
        }
    }

    fun markCompleted(id: String) {
        deleteRecordFiles(id)
        activeTasks.update { list -> list.filterNot { it.id == id } }
        completedEvents.tryEmit(System.currentTimeMillis())
    }

    fun markFailed(id: String) {
        deleteRecordFiles(id)
        activeTasks.update { list -> list.filterNot { it.id == id } }
    }

    private fun deleteRecordFiles(id: String) {
        val dir = stagingDir()
        runCatching { File(dir, "$id$META_SUFFIX").delete() }
        runCatching { File(dir, "$id.bin").delete() }
    }

    private fun refreshActiveList() {
        val records = getPendingRecords()
        activeTasks.value = records.map {
            FileUploadTaskModel(
                id = it.id,
                fileName = it.fileName,
                targetRelativePath = it.targetRelativePath,
                progressPercent = 0f,
                status = FileUploadTaskStatus.QUEUED,
            )
        }
    }

    private fun stagingDir(): File = File(context.filesDir, STAGING_DIR).apply { mkdirs() }

    private fun writeMetadata(dir: File, record: StagedFileUploadRecord) {
        val tmp = File(dir, "${record.id}.tmp")
        val target = File(dir, "${record.id}$META_SUFFIX")
        tmp.writeText(adapter.toJson(record))
        if (!tmp.renameTo(target)) {
            target.writeText(adapter.toJson(record))
            tmp.delete()
        }
    }

    private fun copyUriToFile(uri: Uri, destination: File): Long {
        var total = 0L
        val buffer = ByteArray(64 * 1024)
        try {
            val stream = contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open selected file")
            stream.use { input ->
                FileOutputStream(destination).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        total += read
                    }
                    output.flush()
                }
            }
            return total
        } catch (t: Throwable) {
            destination.delete()
            throw t
        }
    }

    private fun resolveDisplayName(uri: Uri): String =
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "file_${System.currentTimeMillis()}"

    private companion object {
        const val STAGING_DIR = "files_uploads"
        const val META_SUFFIX = ".meta.json"
    }
}
