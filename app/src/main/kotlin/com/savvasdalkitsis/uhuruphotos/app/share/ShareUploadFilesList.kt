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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.foundation.image.api.ui.Thumbnail
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_close
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_file_tree
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.choose_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.close
import uhuruphotos_android.foundation.strings.api.generated.resources.destination_photos_feed
import uhuruphotos_android.foundation.strings.api.generated.resources.destination_up_files
import uhuruphotos_android.foundation.strings.api.generated.resources.files_root
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_folder

@Composable
internal fun ShareUploadFolderCard(
    destinationPath: String,
    onChooseFolder: () -> Unit,
) {
    val rootLabel = stringResource(string.files_root)
    val pathDisplay = if (destinationPath.isEmpty()) {
        rootLabel
    } else {
        "$rootLabel / ${destinationPath.replace("/", " / ")}"
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onChooseFolder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(drawable.ic_folder),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(string.upload_folder),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = pathDisplay,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onChooseFolder) {
                Text(text = stringResource(string.choose_folder))
            }
        }
    }
}

@Composable
internal fun ShareUploadFilesListSection(
    avatarState: AvatarState,
    phase: ShareUploadPhase.Ready,
    onRemoveItem: (String) -> Unit,
    onChooseFolder: () -> Unit,
    modifier: Modifier,
) {
    val mediaItems = phase.items.filter { it.isMedia }
    val fileItems = phase.items.filter { !it.isMedia }
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item("account") {
            ShareUploadAccountCard(avatarState)
        }
        if (phase.filesUserRoot != null) {
            item("folder") {
                ShareUploadFolderCard(
                    destinationPath = phase.filesDestinationPath,
                    onChooseFolder = onChooseFolder,
                )
            }
        }
        if (mediaItems.isNotEmpty()) {
            item("header_media") {
                Text(
                    text = stringResource(string.destination_photos_feed),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(mediaItems, key = { it.uri }) { item ->
                ShareUploadFileRow(item, phase.items.size > 1) { onRemoveItem(item.uri) }
            }
            item("header_files") {
                Text(
                    text = stringResource(string.destination_up_files),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        items(fileItems, key = { it.uri }) { item ->
            ShareUploadFileRow(item, phase.items.size > 1) { onRemoveItem(item.uri) }
        }
    }
}

@Composable
private fun ShareUploadFileRow(
    item: SharedPreviewItem,
    canRemove: Boolean,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (item.isMedia) {
                    Thumbnail(
                        modifier = Modifier.fillMaxSize(),
                        url = item.uri,
                        contentScale = ContentScale.Crop,
                        contentDescription = item.displayName,
                        isVideo = false,
                    )
                } else {
                    Icon(
                        painter = painterResource(drawable.ic_file_tree),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sizeText = SharedIntentParser.formatByteSize(item.sizeBytes)
                if (sizeText.isNotEmpty()) {
                    Text(
                        text = sizeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (canRemove) {
                IconButton(onClick = onRemove) {
                    Icon(
                        painter = painterResource(drawable.ic_close),
                        contentDescription = stringResource(string.close),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
