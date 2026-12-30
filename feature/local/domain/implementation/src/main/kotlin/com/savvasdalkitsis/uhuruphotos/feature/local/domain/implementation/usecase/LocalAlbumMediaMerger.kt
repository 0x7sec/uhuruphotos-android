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
package com.savvasdalkitsis.uhuruphotos.feature.local.domain.implementation.usecase

import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemGroupModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemInstanceModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemModel
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadStatus
import com.savvasdalkitsis.uhuruphotos.feature.uploads.domain.api.model.Uploads

internal class LocalAlbumMediaMerger(
    private val localMedia: List<MediaItemModel>,
    remoteMedia: List<MediaItemModel>,
    uploads: Uploads,
) {
    private data class ContentKey(val hash: MediaItemHashModel, val isVideo: Boolean)

    private val remoteByContent = remoteMedia.associateBy { ContentKey(it.mediaHash, it.id.isVideo) }
    private val processingIds = uploads.jobs
        .filter { it.status == UploadStatus.Processing }
        .mapTo(mutableSetOf()) { it.localItemId }
    private val uploadingIds = uploads.jobs
        .filter { it.status is UploadStatus.Uploading || it.status == UploadStatus.InQueue }
        .mapTo(mutableSetOf()) { it.localItemId }

    fun merge(): List<MediaItemModel> = localMedia.map { local ->
        val remote = remoteByContent[ContentKey(local.mediaHash, local.id.isVideo)]
        when {
            remote != null -> MediaItemGroupModel(
                remoteInstance = remote.withoutBlankDates(),
                localInstances = setOf(local),
            )
            else -> local.withUploadStatus()
        }
    }

    private fun MediaItemModel.withoutBlankDates(): MediaItemModel = when (this) {
        is MediaItemInstanceModel -> copy(
            displayDayDate = displayDayDate?.takeIf { it.isNotBlank() },
            sortableDate = sortableDate?.takeIf { it.isNotBlank() },
        )
        else -> this
    }

    private fun MediaItemModel.withUploadStatus(): MediaItemModel {
        val localId = id
        if (this !is MediaItemInstanceModel || localId !is MediaIdModel.LocalIdModel) return this
        return when (localId.value) {
            in processingIds -> copy(id = localId.toProcessing())
            in uploadingIds -> copy(id = localId.toUploading())
            else -> this
        }
    }
}
