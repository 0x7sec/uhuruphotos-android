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
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileSortOrder
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.FilesActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.FilesMutation
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.FilesStateMapper
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesAvailabilityState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import com.savvasdalkitsis.uhuruphotos.feature.server.view.api.navigation.ServerNavigationRoute
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Action
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Mutation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transformLatest
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.file_operation_failed

sealed class FilesAction : Action<FilesState, FilesActionsContext>

@OptIn(ExperimentalCoroutinesApi::class)
data object Load : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = merge<Mutation<FilesState>>(
        flow {
            val seq = searchSequence.incrementAndGet()
            loadInitialInto(this, state, seq)
        },
        filesUseCase.observeActiveUploads().map { tasks ->
            FilesMutation.SetActiveUploads(FilesStateMapper.toUploadStates(tasks))
        },
        filesUseCase.observeUploadsCompleted().transformLatest {
            if (activeUserRoot.isNotEmpty() && !activeSearching) {
                reloadDirectoryInto(this, activeUserRoot, activePath, activeSortOrder, searchSequence.incrementAndGet())
            }
        },
    )
}

data object Refresh : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetRefreshing(true))
        if (state.userRoot.isEmpty() || state.availability != FilesAvailabilityState.AVAILABLE) {
            loadInitialInto(this, state, searchSequence.incrementAndGet())
        } else if (state.searchActive && state.searchQuery.isNotBlank()) {
            val seq = searchSequence.incrementAndGet()
            performSearchInto(this, state.userRoot, state.searchQuery.trim(), state.sortOrder, seq)
        } else {
            reloadDirectoryInto(this, state.userRoot, state.currentPath, state.sortOrder, searchSequence.incrementAndGet())
        }
    }
}

data class OpenFolder(val relativePath: String) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        if (state.userRoot.isEmpty()) return@flow
        lastSearchedQuery = ""
        emit(FilesMutation.SetSearchMode(false))
        emit(FilesMutation.SetLoading(true))
        reloadDirectoryInto(this, state.userRoot, relativePath, state.sortOrder, searchSequence.incrementAndGet())
    }
}

data object NavigateUp : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        if (state.searchActive) {
            lastSearchedQuery = ""
            emit(FilesMutation.SetSearchMode(false))
            if (state.userRoot.isNotEmpty()) {
                reloadDirectoryInto(this, state.userRoot, state.currentPath, state.sortOrder, searchSequence.incrementAndGet())
            } else {
                searchSequence.incrementAndGet()
            }
            return@flow
        }
        val parent = parentPath(state.currentPath)
        if (state.userRoot.isNotEmpty() && parent != state.currentPath) {
            emit(FilesMutation.SetLoading(true))
            reloadDirectoryInto(this, state.userRoot, parent, state.sortOrder, searchSequence.incrementAndGet())
        }
    }
}

data class ToggleSearch(val active: Boolean) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        searchSequence.incrementAndGet()
        lastSearchedQuery = ""
        activeSearching = active
        emit(FilesMutation.SetSearchMode(active))
        if (!active && state.userRoot.isNotEmpty()) {
            reloadDirectoryInto(this, state.userRoot, state.currentPath, state.sortOrder, searchSequence.incrementAndGet())
        }
    }
}

data class UpdateSearchQuery(val query: String) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.SetSearchQuery(query))
        if (state.userRoot.isEmpty()) return@flow
        activeSearching = true
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            val seq = searchSequence.incrementAndGet()
            lastSearchedQuery = ""
            reloadDirectoryInto(this, state.userRoot, state.currentPath, state.sortOrder, seq, searchActive = true)
        } else if (trimmed != lastSearchedQuery) {
            val seq = searchSequence.incrementAndGet()
            lastSearchedQuery = trimmed
            emit(FilesMutation.SetRefreshing(true))
            performSearchInto(this, state.userRoot, trimmed, state.sortOrder, seq)
        }
    }
}

data class ChangeSortOrder(val sortOrder: FileSortOrder) : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        activeSortOrder = sortOrder
        emit(FilesMutation.SetSortOrder(sortOrder))
    }
}

data object ToggleViewMode : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        emit(FilesMutation.ToggleViewMode)
    }
}

data object OpenServerSetup : FilesAction() {
    override fun FilesActionsContext.handle(state: FilesState): Flow<Mutation<FilesState>> = flow {
        navigator.navigateTo(ServerNavigationRoute)
    }
}

internal suspend fun FilesActionsContext.loadInitialInto(
    collector: FlowCollector<Mutation<FilesState>>,
    state: FilesState,
    seq: Long,
) {
    if (state.searchActive && seq == searchSequence.get()) {
        lastSearchedQuery = ""
        activeSearching = false
        collector.emit(FilesMutation.SetSearchMode(false))
    }
    when (val status = filesUseCase.checkStatus()) {
        is FilesStatusModel.Available -> {
            if (seq == searchSequence.get()) {
                collector.emit(FilesMutation.SetAvailability(FilesAvailabilityState.AVAILABLE, status.userRoot))
                reloadDirectoryInto(collector, status.userRoot, state.currentPath, state.sortOrder, seq)
            }
        }
        FilesStatusModel.Unavailable -> collector.emit(FilesMutation.SetAvailability(FilesAvailabilityState.UNAVAILABLE))
        FilesStatusModel.Unauthenticated -> collector.emit(FilesMutation.SetAvailability(FilesAvailabilityState.UNAUTHENTICATED))
        FilesStatusModel.Offline -> collector.emit(FilesMutation.SetAvailability(FilesAvailabilityState.OFFLINE))
    }
}

internal suspend fun FilesActionsContext.reloadDirectoryInto(
    collector: FlowCollector<Mutation<FilesState>>,
    userRoot: String,
    relativePath: String,
    sortOrder: FileSortOrder,
    expectedSearchSeq: Long,
    searchActive: Boolean = false,
) {
    if (expectedSearchSeq == searchSequence.get()) {
        activeUserRoot = userRoot
        activePath = relativePath
        activeSortOrder = sortOrder
        activeSearching = searchActive
    }
    filesUseCase.listDirectory(userRoot, relativePath)
        .onSuccess { dir ->
            if (shouldEmitDirectory(expectedSearchSeq)) {
                collector.emit(
                    FilesMutation.ShowDirectory(
                        currentPath = dir.relativePath,
                        entries = FilesStateMapper.toItemStates(dir.entries, sortOrder),
                        storageSummary = dir.storageSummary,
                        canWrite = dir.canWrite,
                        canMove = dir.canMove,
                        canDelete = dir.canDelete,
                    )
                )
            }
        }
        .onFailure {
            if (shouldEmitDirectory(expectedSearchSeq)) {
                collector.emit(FilesMutation.SetLoading(false))
                collector.emit(FilesMutation.SetRefreshing(false))
                toaster.show(string.file_operation_failed)
            }
        }
}

private fun FilesActionsContext.shouldEmitDirectory(expectedSearchSeq: Long): Boolean =
    searchSequence.get() == expectedSearchSeq

internal suspend fun FilesActionsContext.performSearchInto(
    collector: FlowCollector<Mutation<FilesState>>,
    userRoot: String,
    query: String,
    sortOrder: FileSortOrder,
    seq: Long,
) {
    filesUseCase.search(userRoot, query)
        .onSuccess { hits ->
            if (activeSearching && searchSequence.get() == seq) {
                collector.emit(FilesMutation.ShowSearchResults(FilesStateMapper.toItemStates(hits, sortOrder)))
            }
        }
        .onFailure {
            if (activeSearching && searchSequence.get() == seq) {
                collector.emit(FilesMutation.SetRefreshing(false))
                toaster.show(string.file_operation_failed)
            }
        }
}

internal fun parentPath(path: String): String {
    val clean = path.trim('/')
    val idx = clean.lastIndexOf('/')
    return if (idx < 0) "" else clean.substring(0, idx)
}
