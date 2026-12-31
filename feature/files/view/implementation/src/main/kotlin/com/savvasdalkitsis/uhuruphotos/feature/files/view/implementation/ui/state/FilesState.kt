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
package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state

import androidx.compose.runtime.Immutable
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileSortOrder
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class FilesAvailabilityState {
    LOADING,
    AVAILABLE,
    UNAVAILABLE,
    UNAUTHENTICATED,
    OFFLINE,
}

@Immutable
data class FileItemState(
    val name: String,
    val relativePath: String,
    val downloadPath: String,
    val thumbnailUrl: String?,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val sizeLabel: String,
    val modifiedEpochSeconds: Long,
    val modifiedLabel: String,
    val extension: String,
    val itemCount: Int? = null,
)

@Immutable
data class FileUploadItemState(
    val id: String,
    val fileName: String,
    val progressPercent: Float,
    val isUploading: Boolean,
)

@Immutable
data class FilesState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isBusy: Boolean = false,
    val availability: FilesAvailabilityState = FilesAvailabilityState.LOADING,
    val userRoot: String = "",
    val currentPath: String = "",
    val entries: ImmutableList<FileItemState> = persistentListOf(),
    val storageSummary: String? = null,
    val canWrite: Boolean = false,
    val canMove: Boolean = false,
    val canDelete: Boolean = false,
    val sortOrder: FileSortOrder = FileSortOrder.NAME_ASC,
    val isGridView: Boolean = false,
    val searchActive: Boolean = false,
    val searchQuery: String = "",
    val activeUploads: ImmutableList<FileUploadItemState> = persistentListOf(),
    val selectedForActions: FileItemState? = null,
    val detailsTarget: FileItemState? = null,
    val showCreateFolderDialog: Boolean = false,
    val renameTarget: FileItemState? = null,
    val deleteTarget: FileItemState? = null,
    val showFabMenu: Boolean = false,
)
