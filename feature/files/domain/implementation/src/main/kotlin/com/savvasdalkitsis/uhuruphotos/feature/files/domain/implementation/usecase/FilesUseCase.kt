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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.usecase

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import com.github.michaelbull.result.Result
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationHeadersUseCase
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileEntryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileUploadTaskModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesDirectoryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.usecase.FilesUseCase
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.repository.FilesUploadRepository
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.CopypartyApiClient
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.CopypartyPathEncoder
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.work.FilesUploadWorker
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.runCatchingWithLog
import com.savvasdalkitsis.uhuruphotos.foundation.result.api.SimpleResult
import com.savvasdalkitsis.uhuruphotos.foundation.worker.api.usecase.WorkScheduleUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import se.ansman.dagger.auto.AutoBind
import java.io.File
import java.io.FileInputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject

@AutoBind
class FilesUseCase @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiClient: CopypartyApiClient,
    private val uploadRepository: FilesUploadRepository,
    private val workScheduleUseCase: WorkScheduleUseCase,
    private val authenticationHeadersUseCase: AuthenticationHeadersUseCase,
) : FilesUseCase {

    override suspend fun checkStatus(): FilesStatusModel = withContext(Dispatchers.IO) {
        apiClient.checkStatus()
    }

    override suspend fun listDirectory(
        userRoot: String,
        relativePath: String,
    ): Result<FilesDirectoryModel, Throwable> = withContext(Dispatchers.IO) {
        runCatchingWithLog {
            apiClient.listDirectory(userRoot, relativePath)
        }
    }

    override suspend fun search(
        userRoot: String,
        query: String,
    ): Result<List<FileEntryModel>, Throwable> = withContext(Dispatchers.IO) {
        runCatchingWithLog {
            apiClient.search(userRoot, query)
        }
    }

    override suspend fun createFolder(
        userRoot: String,
        parentRelativePath: String,
        folderName: String,
    ): SimpleResult = withContext(Dispatchers.IO) {
        runCatchingWithLog {
            apiClient.createFolder(userRoot, parentRelativePath, folderName)
        }
    }

    override suspend fun rename(
        userRoot: String,
        entry: FileEntryModel,
        newName: String,
    ): SimpleResult = withContext(Dispatchers.IO) {
        runCatchingWithLog {
            apiClient.rename(userRoot, entry, newName)
        }
    }

    override suspend fun delete(
        userRoot: String,
        entry: FileEntryModel,
    ): SimpleResult = withContext(Dispatchers.IO) {
        runCatchingWithLog {
            apiClient.delete(userRoot, entry)
        }
    }

    override suspend fun enqueueUploads(
        userRoot: String,
        targetRelativePath: String,
        uris: List<String>,
    ): Result<Int, Throwable> = withContext(Dispatchers.IO) {
        runCatchingWithLog {
            var count = 0
            for (uri in uris) {
                uploadRepository.stageUri(userRoot, targetRelativePath, uri)
                count++
            }
            if (count > 0) {
                workScheduleUseCase.scheduleNow(
                    workName = FilesUploadWorker.WORK_NAME,
                    klass = FilesUploadWorker::class,
                    existingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE,
                    networkRequirement = NetworkType.CONNECTED,
                    requiresCharging = false,
                )
            }
            count
        }
    }

    override suspend fun downloadToCache(entry: FileEntryModel): Result<File, Throwable> =
        withContext(Dispatchers.IO) {
            runCatchingWithLog {
                val safeName = CopypartyPathEncoder.sanitizeSingleName(entry.name)
                    .ifEmpty { "download_${System.currentTimeMillis()}" }
                val dest = File(File(context.cacheDir, "share_cache/files"), safeName)
                apiClient.downloadToFile(entry.downloadPath, dest)
                dest
            }
        }

    override suspend fun saveToDownloads(entry: FileEntryModel): Result<String, Throwable> =
        withContext(Dispatchers.IO) {
            runCatchingWithLog {
                val safeName = CopypartyPathEncoder.sanitizeSingleName(entry.name)
                    .ifEmpty { "download_${System.currentTimeMillis()}" }
                val cached = File(File(context.cacheDir, "share_cache/files"), safeName)
                apiClient.downloadToFile(entry.downloadPath, cached)
                copyToSystemDownloads(cached, safeName, entry.extension)
                safeName
            }
        }

    override suspend fun buildBrowserUrl(userRoot: String, relativePath: String): String? =
        withContext(Dispatchers.IO) {
            val baseUrl = apiClient.activeServerUrl() ?: return@withContext null
            val encodedPath = CopypartyPathEncoder.encodeFullPath(userRoot, relativePath, trailingSlash = true)
            val fullUrl = "$baseUrl$encodedPath"
            val token = authenticationHeadersUseCase.headers(fullUrl)
                .firstOrNull { it.first.equals("Authorization", ignoreCase = true) }
                ?.second
                ?.removePrefix("Bearer ")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            if (token != null) {
                val encodedToken = URLEncoder.encode(token, StandardCharsets.UTF_8.name())
                "$fullUrl?up_jwt=$encodedToken"
            } else {
                fullUrl
            }
        }

    override fun observeActiveUploads(): Flow<List<FileUploadTaskModel>> =
        uploadRepository.observeActiveUploads()

    override fun observeUploadsCompleted(): Flow<Long> =
        uploadRepository.observeUploadsCompleted()

    private fun copyToSystemDownloads(source: File, fileName: String, extension: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mimeType = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(extension.lowercase())
                ?: "application/octet-stream"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create Downloads entry")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(source).use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Could not open Downloads output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloadsDir.mkdirs()
            source.copyTo(File(downloadsDir, fileName), overwrite = true)
        }
    }
}
