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

import androidx.compose.runtime.Immutable
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import kotlinx.collections.immutable.ImmutableList

@Immutable
data class SharedPreviewItem(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isVideo: Boolean,
)

@Immutable
data class ShareUploadScreenState(
    val avatarState: AvatarState = AvatarState(),
    val phase: ShareUploadPhase = ShareUploadPhase.Loading,
)

@Immutable
sealed interface ShareUploadPhase {
    data object Loading : ShareUploadPhase
    data object NoSupportedMedia : ShareUploadPhase
    data object NotSignedIn : ShareUploadPhase
    data class UploadUnavailable(val notAllowed: Boolean) : ShareUploadPhase
    data class Ready(
        val items: ImmutableList<SharedPreviewItem>,
        val skippedCount: Int,
    ) : ShareUploadPhase
    data class Staging(
        val completed: Int,
        val total: Int,
    ) : ShareUploadPhase
    data object Error : ShareUploadPhase
}

sealed interface ShareUploadEvent {
    data class Queued(val queuedCount: Int, val failedCount: Int) : ShareUploadEvent
    data object Dismiss : ShareUploadEvent
}
