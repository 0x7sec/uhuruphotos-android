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
package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam

import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileEntryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileSortOrder
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileUploadTaskModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileUploadTaskStatus
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileUploadItemState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object FilesStateMapper {

    fun toItemStates(
        entries: List<FileEntryModel>,
        sortOrder: FileSortOrder,
    ): ImmutableList<FileItemState> = sortEntries(entries, sortOrder)
        .map { it.toItemState() }
        .toImmutableList()

    fun sortItemStates(
        entries: List<FileItemState>,
        sortOrder: FileSortOrder,
    ): ImmutableList<FileItemState> {
        val comparator = when (sortOrder) {
            FileSortOrder.NAME_ASC -> compareBy<FileItemState>({ !it.isDirectory }, { it.name.lowercase(Locale.US) })
            FileSortOrder.DATE_DESC -> compareBy<FileItemState>({ !it.isDirectory }, { -it.modifiedEpochSeconds })
            FileSortOrder.SIZE_DESC -> compareBy<FileItemState>({ !it.isDirectory }, { -it.sizeBytes })
        }
        return entries.sortedWith(comparator).toImmutableList()
    }

    fun toUploadStates(tasks: List<FileUploadTaskModel>): ImmutableList<FileUploadItemState> =
        tasks.map {
            FileUploadItemState(
                id = it.id,
                fileName = it.fileName,
                progressPercent = it.progressPercent,
                isUploading = it.status == FileUploadTaskStatus.UPLOADING,
            )
        }.toImmutableList()

    fun toDomain(item: FileItemState) = FileEntryModel(
        name = item.name,
        relativePath = item.relativePath,
        downloadPath = item.downloadPath,
        thumbnailUrl = item.thumbnailUrl,
        isDirectory = item.isDirectory,
        sizeBytes = item.sizeBytes,
        modifiedEpochSeconds = item.modifiedEpochSeconds,
        extension = item.extension,
        itemCount = item.itemCount,
    )

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024.0 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        return if (index == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[index])
    }

    fun formatTimestamp(epochSeconds: Long): String {
        if (epochSeconds <= 0L) return ""
        return SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(epochSeconds * 1000L))
    }

    private fun FileEntryModel.toItemState() = FileItemState(
        name = name,
        relativePath = relativePath,
        downloadPath = downloadPath,
        thumbnailUrl = thumbnailUrl,
        isDirectory = isDirectory,
        sizeBytes = sizeBytes,
        sizeLabel = if (isDirectory) "" else formatSize(sizeBytes),
        modifiedEpochSeconds = modifiedEpochSeconds,
        modifiedLabel = formatTimestamp(modifiedEpochSeconds),
        extension = extension,
        itemCount = itemCount,
    )

    private fun sortEntries(
        entries: List<FileEntryModel>,
        sortOrder: FileSortOrder,
    ): List<FileEntryModel> {
        val comparator = when (sortOrder) {
            FileSortOrder.NAME_ASC -> compareBy<FileEntryModel>({ !it.isDirectory }, { it.name.lowercase(Locale.US) })
            FileSortOrder.DATE_DESC -> compareBy<FileEntryModel>({ !it.isDirectory }, { -it.modifiedEpochSeconds })
            FileSortOrder.SIZE_DESC -> compareBy<FileEntryModel>({ !it.isDirectory }, { -it.sizeBytes })
        }
        return entries.sortedWith(comparator)
    }
}
