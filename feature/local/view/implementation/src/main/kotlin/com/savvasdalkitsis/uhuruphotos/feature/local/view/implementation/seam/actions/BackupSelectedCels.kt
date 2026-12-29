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
package com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.actions

import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumMutation.ShowCannotCheckUploadStatusDialog
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumMutation.ShowCannotUploadDialog
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.LocalAlbumMutation.ShowUpsellDialog
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.ui.state.LocalAlbumState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CanUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CannotUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.NotSetUpWithAServer
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.UnableToCheck
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadItem
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Mutation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.media_sync_status_uploading

data class BackupSelectedCels(val selectedIds: Set<MediaIdModel<*>>) : LocalAlbumAction() {

    override fun LocalAlbumActionsContext.handle(state: LocalAlbumState): Flow<Mutation<LocalAlbumState>> = flow {
        val localIds = selectedIds.filterNot { it.hasRemote }.flatMap(MediaIdModel<*>::findLocals)
        if (localIds.isNotEmpty()) {
            when (uploadUseCase.canUpload()) {
                CanUpload -> upload(localIds)
                CannotUpload -> emit(ShowCannotUploadDialog)
                UnableToCheck -> emit(ShowCannotCheckUploadStatusDialog)
                NotSetUpWithAServer -> emit(ShowUpsellDialog(true))
            }
        }
        clearSelection()
    }

    private suspend fun LocalAlbumActionsContext.upload(localIds: List<LocalIdModel>) {
        publishToFeed(localIds)
        uploadUseCase.markAsUploading(items = localIds.toUploadItems())
        toaster.show(string.media_sync_status_uploading)
    }

    private fun LocalAlbumActionsContext.publishToFeed(localIds: List<LocalIdModel>) {
        val publishedFolders = portfolioUseCase.getPublishedFolderIds()
        localIds
            .filterNot { it.folderId in publishedFolders }
            .forEach { local -> portfolioUseCase.publishItemToPortfolio(local.value, local.folderId, true) }
    }

    private fun List<LocalIdModel>.toUploadItems(): Array<UploadItem> = map {
        UploadItem(id = it.value, contentUri = it.contentUri)
    }.toTypedArray()
}
