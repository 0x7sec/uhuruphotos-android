/*
Copyright 2023 Savvas Dalkitsis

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
@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.seam.action.GalleryAction
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui.Gallery
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui.state.GalleryState
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.actions.AskForDeleteSelectedCels
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.actions.AskForEmptyTrash
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.actions.DeleteSelectedCels
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.actions.EmptyTrash
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.actions.FingerPrintActionPressed
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.actions.HideTrashDialogs
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.seam.actions.TrashAction
import com.savvasdalkitsis.uhuruphotos.feature.trash.view.implementation.state.TrashState
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Either
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Either.Right
import com.savvasdalkitsis.uhuruphotos.foundation.sharedelement.api.SharedElementId
import com.savvasdalkitsis.uhuruphotos.foundation.sharedelement.api.sharedElement
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.dialogs.YesNoDialog
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.icon.UhuruActionIcon
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_clear_all
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_delete
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_fingerprint
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.delete_permanently
import uhuruphotos_android.foundation.strings.api.generated.resources.delete_permanently_confirmation
import uhuruphotos_android.foundation.strings.api.generated.resources.empty_trash
import uhuruphotos_android.foundation.strings.api.generated.resources.empty_trash_confirmation

@Composable
internal fun SharedTransitionScope.TrashAlbumPage(
    state: Pair<GalleryState, TrashState>,
    action: (Either<GalleryAction, TrashAction>) -> Unit
) {
    Box(Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background))
    {
        Gallery(
            modifier = Modifier
                .sharedElement(SharedElementId.trash()),
            titleSharedElementId = SharedElementId.trashTitle(),
            state = state.first,
            additionalActionBarContent = {
                TrashActionBarContent(state, action)
            },
            action = {
                action(Either.Left(it))
            },
        )
        TrashDialogs(state, action)
    }
}

@Composable
private fun TrashActionBarContent(
    state: Pair<GalleryState, TrashState>,
    action: (Either<GalleryAction, TrashAction>) -> Unit,
) {
    val galleryState = state.first
    val trashState = state.second
    if (galleryState.hasSelection) {
        UhuruActionIcon(
            onClick = { action(Right(AskForDeleteSelectedCels)) },
            icon = drawable.ic_delete,
            contentDescription = stringResource(string.delete_permanently),
        )
    } else {
        if (trashState.displayFingerPrintAction) {
            UhuruActionIcon(
                onClick = { action(Right(FingerPrintActionPressed)) },
                icon = drawable.ic_fingerprint,
            )
        }
        if (galleryState.collageState.clusters.isNotEmpty()) {
            UhuruActionIcon(
                onClick = { action(Right(AskForEmptyTrash)) },
                icon = drawable.ic_clear_all,
                contentDescription = stringResource(string.empty_trash),
            )
        }
    }
}

@Composable
private fun TrashDialogs(
    state: Pair<GalleryState, TrashState>,
    action: (Either<GalleryAction, TrashAction>) -> Unit,
) {
    val galleryState = state.first
    val trashState = state.second
    if (trashState.showEmptyTrashConfirmationDialog) {
        YesNoDialog(
            title = stringResource(string.empty_trash),
            onDismiss = { action(Right(HideTrashDialogs)) },
            onYes = { action(Right(EmptyTrash)) },
        ) {
            Text(stringResource(string.empty_trash_confirmation))
        }
    }
    if (trashState.showDeleteSelectionConfirmationDialog) {
        val remoteIds = galleryState.selectedCels.mapNotNull { it.mediaItem.id.findRemote?.value }.toSet()
        YesNoDialog(
            title = stringResource(string.delete_permanently),
            onDismiss = { action(Right(HideTrashDialogs)) },
            onYes = { action(Right(DeleteSelectedCels(remoteIds))) },
        ) {
            Text(stringResource(string.delete_permanently_confirmation))
        }
    }
}
