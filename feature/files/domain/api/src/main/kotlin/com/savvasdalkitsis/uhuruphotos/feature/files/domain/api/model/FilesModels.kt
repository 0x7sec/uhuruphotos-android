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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model

sealed interface FilesStatusModel {
    data class Available(
        val username: String,
        val basePath: String,
        val userRoot: String,
    ) : FilesStatusModel

    data object Unavailable : FilesStatusModel
    data object Unauthenticated : FilesStatusModel
    data object Offline : FilesStatusModel
}

data class FileEntryModel(
    val name: String,
    val relativePath: String,
    val downloadPath: String,
    val thumbnailUrl: String?,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedEpochSeconds: Long,
    val extension: String,
    val itemCount: Int? = null,
)

data class FilesDirectoryModel(
    val relativePath: String,
    val entries: List<FileEntryModel>,
    val storageSummary: String?,
    val canWrite: Boolean,
    val canMove: Boolean,
    val canDelete: Boolean,
)

enum class FileSortOrder {
    NAME_ASC,
    DATE_DESC,
    SIZE_DESC,
}

enum class FileUploadTaskStatus {
    QUEUED,
    UPLOADING,
    FAILED,
}

data class FileUploadTaskModel(
    val id: String,
    val fileName: String,
    val targetRelativePath: String,
    val progressPercent: Float,
    val status: FileUploadTaskStatus,
)
