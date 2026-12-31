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
import com.savvasdalkitsis.uhuruphotos.feature.avatar.domain.api.usecase.AvatarUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedMediaInput
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CanUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CannotUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.NotSetUpWithAServer
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.UnableToCheck
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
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
import javax.inject.Inject

@HiltViewModel
class ShareUploadViewModel @Inject constructor(
    private val sharedIntentParser: SharedIntentParser,
    private val uploadUseCase: UploadUseCase,
    private val sharedUploadUseCase: SharedUploadUseCase,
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
        initialized = true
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
        _state.update {
            it.copy(phase = ready.copy(items = remaining.toImmutableList()))
        }
    }

    fun startUpload() {
        val ready = _state.value.phase as? ShareUploadPhase.Ready ?: return
        if (stagingJob?.isActive == true) return
        val inputs = ready.items.map {
            SharedMediaInput(
                uri = it.uri,
                displayName = it.displayName,
                mimeType = it.mimeType,
                sizeBytes = it.sizeBytes,
            )
        }
        stagingJob = viewModelScope.launch {
            _state.update { it.copy(phase = ShareUploadPhase.Staging(0, inputs.size)) }
            try {
                val result = sharedUploadUseCase.stageAndEnqueue(inputs) { completed, total ->
                    _state.update { it.copy(phase = ShareUploadPhase.Staging(completed, total)) }
                }
                if (result.queuedCount > 0) {
                    _events.tryEmit(ShareUploadEvent.Queued(result.queuedCount, result.failedCount))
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
        stagingJob?.cancel()
        _events.tryEmit(ShareUploadEvent.Dismiss)
    }

    private fun loadIntent(intent: Intent?, contentResolver: ContentResolver) {
        viewModelScope.launch {
            _state.update { it.copy(phase = ShareUploadPhase.Loading) }
            val parsed = withContext(ioDispatcher) {
                sharedIntentParser.parse(intent, contentResolver)
            }
            parsedMedia = parsed
            if (parsed.items.isEmpty()) {
                _state.update { it.copy(phase = ShareUploadPhase.NoSupportedMedia) }
            } else {
                resolveCapability(parsed)
            }
        }
    }

    private suspend fun resolveCapability(parsed: ParsedSharedMedia) {
        val phase = when (withContext(ioDispatcher) { uploadUseCase.canUpload() }) {
            CanUpload -> ShareUploadPhase.Ready(
                items = parsed.items.toImmutableList(),
                skippedCount = parsed.skippedCount,
            )
            CannotUpload -> ShareUploadPhase.UploadUnavailable(notAllowed = true)
            UnableToCheck -> ShareUploadPhase.UploadUnavailable(notAllowed = false)
            NotSetUpWithAServer -> ShareUploadPhase.NotSignedIn
        }
        _state.update { it.copy(phase = phase) }
    }
}
