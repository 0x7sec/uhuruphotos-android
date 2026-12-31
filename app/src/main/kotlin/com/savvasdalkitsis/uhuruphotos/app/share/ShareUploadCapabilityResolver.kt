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

import com.github.michaelbull.result.onFailure
import com.github.michaelbull.result.onSuccess
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.usecase.FilesUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedMediaInput
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CanUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CannotUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.NotSetUpWithAServer
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.UnableToCheck
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import kotlinx.collections.immutable.toImmutableList

internal object ShareUploadCapabilityResolver {

    suspend fun resolve(
        parsed: ParsedSharedMedia,
        uploadUseCase: UploadUseCase,
        filesUseCase: FilesUseCase,
    ): ShareUploadPhase {
        val mediaItems = parsed.items.filter { it.isMedia }
        val fileItems = parsed.items.filter { !it.isMedia }
        return when {
            fileItems.isEmpty() -> resolveMediaOnly(mediaItems, parsed.skippedCount, uploadUseCase)
            mediaItems.isEmpty() -> resolveFilesOnly(fileItems, filesUseCase)
            else -> resolveMixed(parsed.items, mediaItems, fileItems, uploadUseCase, filesUseCase)
        }
    }

    suspend fun enqueueAll(
        ready: ShareUploadPhase.Ready,
        sharedUploadUseCase: SharedUploadUseCase,
        filesUseCase: FilesUseCase,
        onProgress: suspend (Int, Int) -> Unit,
    ): Pair<Int, Int> {
        val mediaItems = ready.items.filter { it.isMedia }
        val fileItems = ready.items.filter { !it.isMedia }
        val total = ready.items.size
        var queued = 0
        var failed = 0
        if (mediaItems.isNotEmpty()) {
            val inputs = mediaItems.map { SharedMediaInput(it.uri, it.displayName, it.mimeType, it.sizeBytes) }
            val result = sharedUploadUseCase.stageAndEnqueue(inputs) { done, _ -> onProgress(done, total) }
            queued += result.queuedCount
            failed += result.failedCount
        }
        if (fileItems.isNotEmpty() && ready.filesUserRoot != null) {
            filesUseCase.enqueueUploads(
                userRoot = ready.filesUserRoot,
                targetRelativePath = ready.filesDestinationPath,
                uris = fileItems.map { it.uri },
            ).onSuccess { count ->
                queued += count
                onProgress(total, total)
            }.onFailure {
                failed += fileItems.size
            }
        }
        return queued to failed
    }

    private suspend fun resolveMediaOnly(
        mediaItems: List<SharedPreviewItem>,
        skippedCount: Int,
        uploadUseCase: UploadUseCase,
    ): ShareUploadPhase = when (uploadUseCase.canUpload()) {
        CanUpload -> ShareUploadPhase.Ready(mediaItems.toImmutableList(), skippedCount)
        CannotUpload -> ShareUploadPhase.UploadUnavailable(notAllowed = true)
        UnableToCheck -> ShareUploadPhase.UploadUnavailable(notAllowed = false)
        NotSetUpWithAServer -> ShareUploadPhase.NotSignedIn
    }

    private suspend fun resolveFilesOnly(
        fileItems: List<SharedPreviewItem>,
        filesUseCase: FilesUseCase,
    ): ShareUploadPhase = when (val status = filesUseCase.checkStatus()) {
        is FilesStatusModel.Available -> ShareUploadPhase.Ready(
            items = fileItems.toImmutableList(),
            skippedCount = 0,
            filesUserRoot = status.userRoot,
        )
        FilesStatusModel.Unauthenticated -> ShareUploadPhase.NotSignedIn
        FilesStatusModel.Unavailable -> ShareUploadPhase.FilesUnavailable
        FilesStatusModel.Offline -> ShareUploadPhase.UploadUnavailable(notAllowed = false)
    }

    private suspend fun resolveMixed(
        allItems: List<SharedPreviewItem>,
        mediaItems: List<SharedPreviewItem>,
        fileItems: List<SharedPreviewItem>,
        uploadUseCase: UploadUseCase,
        filesUseCase: FilesUseCase,
    ): ShareUploadPhase {
        val lpCap = uploadUseCase.canUpload()
        val filesStatus = filesUseCase.checkStatus()
        val userRoot = (filesStatus as? FilesStatusModel.Available)?.userRoot
        return when {
            lpCap == CanUpload && userRoot != null -> ShareUploadPhase.Ready(
                items = allItems.toImmutableList(),
                skippedCount = 0,
                filesUserRoot = userRoot,
            )
            lpCap == CanUpload -> ShareUploadPhase.Ready(
                items = mediaItems.toImmutableList(),
                skippedCount = fileItems.size,
            )
            userRoot != null -> ShareUploadPhase.Ready(
                items = fileItems.toImmutableList(),
                skippedCount = mediaItems.size,
                filesUserRoot = userRoot,
            )
            lpCap == NotSetUpWithAServer || filesStatus == FilesStatusModel.Unauthenticated ->
                ShareUploadPhase.NotSignedIn
            else -> ShareUploadPhase.UploadUnavailable(notAllowed = lpCap == CannotUpload)
        }
    }
}
