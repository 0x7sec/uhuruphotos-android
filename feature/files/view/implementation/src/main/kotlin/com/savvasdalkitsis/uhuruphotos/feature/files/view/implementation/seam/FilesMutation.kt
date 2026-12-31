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

import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileSortOrder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileUploadItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesAvailabilityState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Mutation
import kotlinx.collections.immutable.ImmutableList

sealed class FilesMutation(
    mutation: Mutation<FilesState>,
) : Mutation<FilesState> by mutation {

    data class SetLoading(val loading: Boolean) : FilesMutation({
        it.copy(isLoading = loading)
    })

    data class SetRefreshing(val refreshing: Boolean) : FilesMutation({
        it.copy(isRefreshing = refreshing)
    })

    data class SetBusy(val busy: Boolean) : FilesMutation({
        it.copy(isBusy = busy)
    })

    data class SetAvailability(
        val availability: FilesAvailabilityState,
        val userRoot: String = "",
    ) : FilesMutation({
        it.copy(
            availability = availability,
            userRoot = if (availability == FilesAvailabilityState.AVAILABLE) userRoot else "",
            isLoading = false,
            isRefreshing = false,
        )
    })

    data class ShowDirectory(
        val currentPath: String,
        val entries: ImmutableList<FileItemState>,
        val storageSummary: String?,
        val canWrite: Boolean,
        val canMove: Boolean,
        val canDelete: Boolean,
    ) : FilesMutation({
        it.copy(
            availability = FilesAvailabilityState.AVAILABLE,
            currentPath = currentPath,
            entries = entries,
            storageSummary = storageSummary,
            canWrite = canWrite,
            canMove = canMove,
            canDelete = canDelete,
            isLoading = false,
            isRefreshing = false,
        )
    })

    data class ShowSearchResults(
        val entries: ImmutableList<FileItemState>,
    ) : FilesMutation({
        it.copy(
            entries = entries,
            isLoading = false,
            isRefreshing = false,
        )
    })

    data class SetSearchMode(val active: Boolean) : FilesMutation({
        it.copy(searchActive = active, searchQuery = if (active) it.searchQuery else "")
    })

    data class SetSearchQuery(val query: String) : FilesMutation({
        it.copy(searchQuery = query)
    })

    data class SetSortOrder(val sortOrder: FileSortOrder) : FilesMutation({
        it.copy(
            sortOrder = sortOrder,
            entries = FilesStateMapper.sortItemStates(it.entries, sortOrder),
        )
    })

    data object ToggleViewMode : FilesMutation({
        it.copy(isGridView = !it.isGridView)
    })

    data class SetActiveUploads(val uploads: ImmutableList<FileUploadItemState>) : FilesMutation({
        it.copy(activeUploads = uploads)
    })

    data class SetSelectedForActions(val item: FileItemState?) : FilesMutation({
        it.copy(selectedForActions = item)
    })

    data class SetDetailsTarget(val item: FileItemState?) : FilesMutation({
        it.copy(detailsTarget = item, selectedForActions = null)
    })

    data class SetShowCreateFolder(val show: Boolean) : FilesMutation({
        it.copy(showCreateFolderDialog = show, showFabMenu = false)
    })

    data class SetRenameTarget(val item: FileItemState?) : FilesMutation({
        it.copy(renameTarget = item, selectedForActions = null)
    })

    data class SetDeleteTarget(val item: FileItemState?) : FilesMutation({
        it.copy(deleteTarget = item, selectedForActions = null)
    })

    data class SetShowFabMenu(val show: Boolean) : FilesMutation({
        it.copy(showFabMenu = show)
    })
}
