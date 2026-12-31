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
package com.savvasdalkitsis.uhuruphotos.app.share

import android.content.ContentResolver
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.michaelbull.result.onFailure
import com.github.michaelbull.result.onSuccess
import com.savvasdalkitsis.uhuruphotos.feature.avatar.domain.api.usecase.AvatarUseCase
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.usecase.FilesUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class ShareUploadViewModel @Inject constructor(
    private val sharedIntentParser: SharedIntentParser,
    private val uploadUseCase: UploadUseCase,
    private val sharedUploadUseCase: SharedUploadUseCase,
    private val filesUseCase: FilesUseCase,
    private val avatarUseCase: AvatarUseCase,
) : ViewModel() {

    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    private val _state = MutableStateFlow(ShareUploadScreenState())
    val state: StateFlow<ShareUploadScreenState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ShareUploadEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ShareUploadEvent> = _events.asSharedFlow()

    private var initialized = false
    private var parsedMedia: ParsedSharedMedia? = null
    private var stagingJob: Job? = null
    private var browseJob: Job? = null

    init {
        viewModelScope.launch {
            avatarUseCase.getAvatarState().collect { avatar ->
                _state.update { it.copy(avatarState = avatar) }
            }
        }
    }

    fun initialize(intent: Intent?, contentResolver: ContentResolver) {
        if (initialized) return
        initialized = true
        loadIntent(intent, contentResolver)
    }

    fun handleNewIntent(intent: Intent?, contentResolver: ContentResolver) {
        stagingJob?.cancel()
        browseJob?.cancel()
        initialized = true
        _state.update { it.copy(folderPicker = ShareFolderPickerState()) }
        loadIntent(intent, contentResolver)
    }

    fun retry() {
        val parsed = parsedMedia ?: return
        viewModelScope.launch {
            _state.update { it.copy(phase = ShareUploadPhase.Loading) }
            resolveCapability(parsed)
        }
    }

    fun removeItem(uri: String) {
        val ready = _state.value.phase as? ShareUploadPhase.Ready ?: return
        val remaining = ready.items.filterNot { it.uri == uri }
        if (remaining.isEmpty()) {
            _events.tryEmit(ShareUploadEvent.Dismiss)
            return
        }
        parsedMedia = ParsedSharedMedia(remaining, ready.skippedCount)
        _state.update { it.copy(phase = ready.copy(items = remaining.toImmutableList())) }
    }

    fun openFolderPicker() {
        val ready = _state.value.phase as? ShareUploadPhase.Ready ?: return
        val userRoot = ready.filesUserRoot ?: return
        _state.update {
            it.copy(
                folderPicker = ShareFolderPickerState(
                    isOpen = true,
                    currentPath = ready.filesDestinationPath,
                    isLoading = true,
                )
            )
        }
        loadPickerDirectory(userRoot, ready.filesDestinationPath)
    }

    fun browseFolder(relativePath: String) {
        val userRoot = (_state.value.phase as? ShareUploadPhase.Ready)?.filesUserRoot ?: return
        _state.update {
            it.copy(
                folderPicker = it.folderPicker.copy(
                    currentPath = relativePath,
                    isLoading = true,
                    hasError = false,
                )
            )
        }
        loadPickerDirectory(userRoot, relativePath)
    }

    fun navigateFolderUp() {
        val picker = _state.value.folderPicker
        if (!picker.isOpen) return
        val clean = picker.currentPath.trim('/')
        if (clean.isEmpty()) {
            closeFolderPicker()
            return
        }
        val idx = clean.lastIndexOf('/')
        browseFolder(if (idx < 0) "" else clean.substring(0, idx))
    }

    fun showCreateFolder(show: Boolean) {
        _state.update { it.copy(folderPicker = it.folderPicker.copy(showCreateFolderDialog = show)) }
    }

    fun createFolder(name: String) {
        val trimmed = name.trim()
        showCreateFolder(false)
        if (trimmed.isEmpty()) return
        val userRoot = (_state.value.phase as? ShareUploadPhase.Ready)?.filesUserRoot ?: return
        val parentPath = _state.value.folderPicker.currentPath
        val nextPath = if (parentPath.isEmpty()) trimmed else "$parentPath/$trimmed"
        browseJob?.cancel()
        browseJob = viewModelScope.launch {
            _state.update {
                it.copy(folderPicker = it.folderPicker.copy(isLoading = true, hasError = false))
            }
            withContext(ioDispatcher) {
                filesUseCase.createFolder(userRoot, parentPath, trimmed)
            }.onSuccess {
                browseFolder(nextPath)
            }.onFailure {
                _state.update {
                    it.copy(folderPicker = it.folderPicker.copy(isLoading = false, hasError = true))
                }
            }
        }
    }

    fun confirmSelectedFolder() {
        val ready = _state.value.phase as? ShareUploadPhase.Ready ?: return
        val chosen = _state.value.folderPicker.currentPath
        browseJob?.cancel()
        _state.update {
            it.copy(
                phase = ready.copy(filesDestinationPath = chosen),
                folderPicker = ShareFolderPickerState(),
            )
        }
    }

    fun closeFolderPicker() {
        browseJob?.cancel()
        _state.update { it.copy(folderPicker = ShareFolderPickerState()) }
    }

    fun startUpload() {
        val ready = _state.value.phase as? ShareUploadPhase.Ready ?: return
        if (stagingJob?.isActive == true) return
        stagingJob = viewModelScope.launch {
            _state.update { it.copy(phase = ShareUploadPhase.Staging(0, ready.items.size)) }
            try {
                val (queued, failed) = withContext(ioDispatcher) {
                    ShareUploadCapabilityResolver.enqueueAll(ready, sharedUploadUseCase, filesUseCase) { done, total ->
                        _state.update { it.copy(phase = ShareUploadPhase.Staging(done, total)) }
                    }
                }
                if (queued > 0) {
                    _events.tryEmit(ShareUploadEvent.Queued(queued, failed))
                } else {
                    _state.update { it.copy(phase = ShareUploadPhase.Error) }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                _state.update { it.copy(phase = ShareUploadPhase.Error) }
            }
        }
    }

    fun cancel() {
        if (_state.value.folderPicker.isOpen) {
            closeFolderPicker()
            return
        }
        stagingJob?.cancel()
        _events.tryEmit(ShareUploadEvent.Dismiss)
    }

    private fun loadIntent(intent: Intent?, contentResolver: ContentResolver) {
        viewModelScope.launch {
            _state.update { it.copy(phase = ShareUploadPhase.Loading) }
            val parsed = withContext(ioDispatcher) { sharedIntentParser.parse(intent, contentResolver) }
            parsedMedia = parsed
            if (parsed.items.isEmpty()) {
                _state.update { it.copy(phase = ShareUploadPhase.NoSupportedMedia) }
            } else {
                resolveCapability(parsed)
            }
        }
    }

    private suspend fun resolveCapability(parsed: ParsedSharedMedia) {
        val phase = withContext(ioDispatcher) {
            ShareUploadCapabilityResolver.resolve(parsed, uploadUseCase, filesUseCase)
        }
        _state.update { it.copy(phase = phase) }
    }

    private fun loadPickerDirectory(userRoot: String, relativePath: String) {
        browseJob?.cancel()
        browseJob = viewModelScope.launch {
            withContext(ioDispatcher) {
                filesUseCase.listDirectory(userRoot, relativePath)
            }.onSuccess { dir ->
                val folders = dir.entries
                    .filter { it.isDirectory }
                    .sortedBy { it.name.lowercase(Locale.US) }
                    .map { ShareFolderEntry(it.name, it.relativePath, it.itemCount) }
                    .toImmutableList()
                _state.update {
                    it.copy(
                        folderPicker = it.folderPicker.copy(
                            currentPath = dir.relativePath,
                            folders = folders,
                            isLoading = false,
                            hasError = false,
                        )
                    )
                }
            }.onFailure {
                _state.update {
                    it.copy(
                        folderPicker = it.folderPicker.copy(
                            folders = persistentListOf(),
                            isLoading = false,
                            hasError = true,
                        )
                    )
                }
            }
        }
    }
}
