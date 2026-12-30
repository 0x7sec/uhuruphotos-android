/*
Copyright 2022 Savvas Dalkitsis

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

package com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.ui.state.FeedMediaItemSyncDisplayState
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.ui.state.FeedMediaItemSyncDisplayState.ALWAYS_OFF
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.ui.state.FeedMediaItemSyncDisplayState.ALWAYS_ON
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.ui.state.FeedMediaItemSyncDisplayState.SHOW_ON_SCROLL
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.seam.action.GalleryAction
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui.Gallery
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui.state.GalleryState
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.actions.BackupSelectedCels
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.actions.DismissUploadDialogs
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.actions.LocalAlbumAction
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.actions.Login
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.seam.actions.SetContributingToPortfolio
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.ui.state.LocalAlbumState
import com.savvasdalkitsis.uhuruphotos.feature.upload.view.api.ui.UploadErrorDialog
import com.savvasdalkitsis.uhuruphotos.feature.upload.view.api.ui.state.UploadErrorDialogModeState
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Either
import com.savvasdalkitsis.uhuruphotos.foundation.sharedelement.api.SharedElementId
import com.savvasdalkitsis.uhuruphotos.foundation.sharedelement.api.sharedElement
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.NoContent
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.dialogs.UpsellDialog
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.grid.smart.rememberSmartGridState
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.icon.UhuruActionIcon
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.icon.UhuruToggleableActionIcon
import dev.shreyaspatil.permissionflow.compose.rememberPermissionFlowRequestLauncher
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_cloud_upload
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_feed
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.grant_permissions
import uhuruphotos_android.foundation.strings.api.generated.resources.media_sync_status_uploading
import uhuruphotos_android.foundation.strings.api.generated.resources.missing_permissions
import uhuruphotos_android.foundation.strings.api.generated.resources.no_media

@Composable
fun SharedTransitionScope.LocalAlbumPage(
    state: Pair<GalleryState, LocalAlbumState>,
    action: (Either<GalleryAction, LocalAlbumAction>) -> Unit
) {
    val galleryState = state.first
    val albumState = state.second

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LocalAlbumGallery(galleryState, albumState, action)
        UploadDialogs(albumState, action)
    }
}

@Composable
private fun SharedTransitionScope.LocalAlbumGallery(
    galleryState: GalleryState,
    albumState: LocalAlbumState,
    action: (Either<GalleryAction, LocalAlbumAction>) -> Unit,
) {
    val albumId = albumState.albumId
    val gridState = rememberSmartGridState(galleryState.collageState.collageDisplayState.usingStaggeredGrid)
    val showSyncState by remember(albumState.syncItemDisplay, gridState) {
        derivedStateOf {
            shouldShowSyncState(albumState.syncItemDisplay, gridState.isScrollInProgress)
        }
    }
    Gallery(
        modifier = Modifier.then(
            if (albumId != null) {
                Modifier.sharedElement(SharedElementId.localAlbum(albumId))
            } else {
                Modifier
            }
        ),
        titleSharedElementId = albumId?.let { SharedElementId.localAlbumTitle(it) },
        state = galleryState,
        showSyncState = showSyncState,
        gridState = gridState,
        action = { action(Either.Left(it)) },
        additionalActionBarContent = {
            AlbumActionBarContent(galleryState, albumState) { action(Either.Right(it)) }
        },
        emptyContent = {
            EmptyAlbumContent(albumState)
        },
    )
}

internal fun shouldShowSyncState(
    display: FeedMediaItemSyncDisplayState,
    isScrolling: Boolean,
): Boolean = when (display) {
    SHOW_ON_SCROLL -> isScrolling
    ALWAYS_ON -> true
    ALWAYS_OFF -> false
}

@Composable
private fun AlbumActionBarContent(
    galleryState: GalleryState,
    albumState: LocalAlbumState,
    action: (LocalAlbumAction) -> Unit,
) {
    if (galleryState.hasSelection) {
        UhuruActionIcon(
            onClick = {
                action(BackupSelectedCels(galleryState.selectedCels.map { it.mediaItem.id }.toSet()))
            },
            icon = drawable.ic_cloud_upload,
            contentDescription = stringResource(string.media_sync_status_uploading),
        )
    } else {
        albumState.contributingToPortfolio?.let { contributing ->
            UhuruToggleableActionIcon(
                onClick = {
                    action(SetContributingToPortfolio(!contributing))
                },
                icon = drawable.ic_feed,
                selected = contributing,
            )
        }
    }
}

@Composable
private fun EmptyAlbumContent(albumState: LocalAlbumState) {
    val permissionLauncher = rememberPermissionFlowRequestLauncher()
    if (albumState.deniedPermissions.isNotEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                verticalArrangement = spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = stringResource(string.missing_permissions))
                Button(
                    onClick = {
                        permissionLauncher.launch(albumState.deniedPermissions.toTypedArray())
                    },
                ) {
                    Text(text = stringResource(string.grant_permissions))
                }
            }
        }
    } else {
        NoContent(string.no_media)
    }
}

@Composable
private fun UploadDialogs(
    albumState: LocalAlbumState,
    action: (Either<GalleryAction, LocalAlbumAction>) -> Unit,
) {
    if (albumState.showCannotUploadDialog) {
        UploadErrorDialog(
            mode = UploadErrorDialogModeState.NOT_ALLOWED,
            onDismiss = { action(Either.Right(DismissUploadDialogs)) },
        )
    }
    if (albumState.showCannotCheckUploadStatusDialog) {
        UploadErrorDialog(
            mode = UploadErrorDialogModeState.ERROR_CHECKING,
            onDismiss = { action(Either.Right(DismissUploadDialogs)) },
        )
    }
    if (albumState.showUpsellDialog) {
        UpsellDialog(
            onDismiss = { action(Either.Right(DismissUploadDialogs)) },
        ) {
            action(Either.Right(Login))
        }
    }
}
