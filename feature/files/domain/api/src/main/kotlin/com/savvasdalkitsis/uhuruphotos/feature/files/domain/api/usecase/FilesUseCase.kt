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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.usecase

import com.github.michaelbull.result.Result
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileEntryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileUploadTaskModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesDirectoryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesStatusModel
import com.savvasdalkitsis.uhuruphotos.foundation.result.api.SimpleResult
import kotlinx.coroutines.flow.Flow
import java.io.File

interface FilesUseCase {

    suspend fun checkStatus(): FilesStatusModel

    suspend fun listDirectory(
        userRoot: String,
        relativePath: String,
    ): Result<FilesDirectoryModel, Throwable>

    suspend fun search(
        userRoot: String,
        query: String,
    ): Result<List<FileEntryModel>, Throwable>

    suspend fun createFolder(
        userRoot: String,
        parentRelativePath: String,
        folderName: String,
    ): SimpleResult

    suspend fun rename(
        userRoot: String,
        entry: FileEntryModel,
        newName: String,
    ): SimpleResult

    suspend fun delete(
        userRoot: String,
        entry: FileEntryModel,
    ): SimpleResult

    suspend fun enqueueUploads(
        userRoot: String,
        targetRelativePath: String,
        uris: List<String>,
    ): Result<Int, Throwable>

    suspend fun downloadToCache(
        entry: FileEntryModel,
    ): Result<File, Throwable>

    suspend fun saveToDownloads(
        entry: FileEntryModel,
    ): Result<String, Throwable>

    suspend fun buildBrowserUrl(
        userRoot: String,
        relativePath: String,
    ): String?

    fun observeActiveUploads(): Flow<List<FileUploadTaskModel>>

    fun observeUploadsCompleted(): Flow<Long>
}
