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
package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions

import com.github.michaelbull.result.onFailure
import com.github.michaelbull.result.onSuccess
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.FilesActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.FilesMutation
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.FilesStateMapper
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Mutation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.could_not_find_app_to_open
import uhuruphotos_android.foundation.strings.api.generated.resources.file_operation_failed
import uhuruphotos_android.foundation.strings.api.generated.resources.file_saved_to_downloads
import uhuruphotos_android.foundation.strings.api.generated.resources.uploading_files

data class ToggleFabMenu(val show: Boolean) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetShowFabMenu(show))
    }
}

data class ShowCreateFolder(val show: Boolean) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetShowCreateFolder(show))
    }
}

data class CreateFolder(val name: String) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetShowCreateFolder(false))
        if (state.userRoot.isEmpty() || name.isBlank()) return@flow
        emit(FilesMutation.SetBusy(true))
        filesUseCase.createFolder(state.userRoot, state.currentPath, name.trim())
            .onSuccess { reloadDirectoryInto(this, state.userRoot, state.currentPath, state.sortOrder, searchSequence.incrementAndGet()) }
            .onFailure { toaster.show(string.file_operation_failed) }
        emit(FilesMutation.SetBusy(false))
    }
}

data class ShowFileActions(val item: FileItemState?) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetSelectedForActions(item))
    }
}

data class ShowFileDetails(val item: FileItemState?) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetDetailsTarget(item))
    }
}

data class ShowRenameDialog(val item: FileItemState?) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetRenameTarget(item))
    }
}

data class ConfirmRename(val item: FileItemState, val newName: String) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetRenameTarget(null))
        if (state.userRoot.isEmpty() || newName.isBlank()) return@flow
        emit(FilesMutation.SetBusy(true))
        filesUseCase.rename(state.userRoot, FilesStateMapper.toDomain(item), newName.trim())
            .onSuccess { reloadDirectoryInto(this, state.userRoot, state.currentPath, state.sortOrder, searchSequence.incrementAndGet()) }
            .onFailure { toaster.show(string.file_operation_failed) }
        emit(FilesMutation.SetBusy(false))
    }
}

data class ShowDeleteDialog(val item: FileItemState?) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetDeleteTarget(item))
    }
}

data class ConfirmDelete(val item: FileItemState) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetDeleteTarget(null))
        if (state.userRoot.isEmpty()) return@flow
        emit(FilesMutation.SetBusy(true))
        filesUseCase.delete(state.userRoot, FilesStateMapper.toDomain(item))
            .onSuccess { reloadDirectoryInto(this, state.userRoot, state.currentPath, state.sortOrder, searchSequence.incrementAndGet()) }
            .onFailure { toaster.show(string.file_operation_failed) }
        emit(FilesMutation.SetBusy(false))
    }
}

data class UploadUris(val uris: List<String>) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetShowFabMenu(false))
        if (state.userRoot.isEmpty() || uris.isEmpty()) return@flow
        emit(FilesMutation.SetBusy(true))
        filesUseCase.enqueueUploads(state.userRoot, state.currentPath, uris)
            .onSuccess { count -> if (count > 0) toaster.show(string.uploading_files) }
            .onFailure { toaster.show(string.file_operation_failed) }
        emit(FilesMutation.SetBusy(false))
    }
}

data class OpenFile(val item: FileItemState) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetSelectedForActions(null))
        emit(FilesMutation.SetBusy(true))
        filesUseCase.downloadToCache(FilesStateMapper.toDomain(item))
            .onSuccess { file ->
                if (!openFileExternally(file, item.extension)) {
                    toaster.show(string.could_not_find_app_to_open)
                }
            }
            .onFailure { toaster.show(string.file_operation_failed) }
        emit(FilesMutation.SetBusy(false))
    }
}

data class ShareFile(val item: FileItemState) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetSelectedForActions(null))
        emit(FilesMutation.SetBusy(true))
        filesUseCase.downloadToCache(FilesStateMapper.toDomain(item))
            .onSuccess { file ->
                if (!shareFileExternally(file, item.extension)) {
                    toaster.show(string.file_operation_failed)
                }
            }
            .onFailure { toaster.show(string.file_operation_failed) }
        emit(FilesMutation.SetBusy(false))
    }
}

data class DownloadFile(val item: FileItemState) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetSelectedForActions(null))
        emit(FilesMutation.SetBusy(true))
        filesUseCase.saveToDownloads(FilesStateMapper.toDomain(item))
            .onSuccess { toaster.show(string.file_saved_to_downloads) }
            .onFailure { toaster.show(string.file_operation_failed) }
        emit(FilesMutation.SetBusy(false))
    }
}

data object OpenInBrowser : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        if (state.userRoot.isEmpty()) return@flow
        val url = filesUseCase.buildBrowserUrl(state.userRoot, state.currentPath) ?: return@flow
        if (!openUrlInBrowser(url)) {
            toaster.show(string.could_not_find_app_to_open)
        }
    }
}
