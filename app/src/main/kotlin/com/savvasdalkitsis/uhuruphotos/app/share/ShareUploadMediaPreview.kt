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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.UhuruAvatar
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.ServerKindState
import com.savvasdalkitsis.uhuruphotos.foundation.image.api.ui.Thumbnail
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_close
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_videocam
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.plurals
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.cancel
import uhuruphotos_android.foundation.strings.api.generated.resources.close
import uhuruphotos_android.foundation.strings.api.generated.resources.local_server
import uhuruphotos_android.foundation.strings.api.generated.resources.public_server
import uhuruphotos_android.foundation.strings.api.generated.resources.unsupported_files_skipped
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_now
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_x_items
import uhuruphotos_android.foundation.strings.api.generated.resources.x_photos
import uhuruphotos_android.foundation.strings.api.generated.resources.x_videos

@Composable
internal fun ShareUploadReadyBody(
    avatarState: AvatarState,
    phase: ShareUploadPhase.Ready,
    onRemoveItem: (String) -> Unit,
    onUpload: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ShareUploadAccountRow(avatarState)
        ShareUploadPreviewSection(phase.items, onRemoveItem)
        ShareUploadSummary(phase)
        ShareUploadReadyActions(phase.items.size, onUpload, onDismiss)
    }
}

@Composable
private fun ShareUploadAccountRow(avatarState: AvatarState) {
    val serverLabel = when (avatarState.serverKind) {
        ServerKindState.LOCAL -> string.local_server
        ServerKindState.PUBLIC -> string.public_server
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UhuruAvatar(state = avatarState, size = 40.dp)
        Column(modifier = Modifier.weight(1f)) {
            if (avatarState.userFullName.isNotBlank()) {
                Text(
                    text = avatarState.userFullName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(serverLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ShareUploadPreviewSection(
    items: ImmutableList<SharedPreviewItem>,
    onRemoveItem: (String) -> Unit,
) {
    if (items.size == 1) {
        ShareUploadSinglePreview(items.first())
    } else {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.uri }) { item ->
                ShareUploadMediaTile(item = item, onRemove = { onRemoveItem(item.uri) })
            }
        }
    }
}

@Composable
private fun ShareUploadSinglePreview(item: SharedPreviewItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp))) {
            Thumbnail(
                modifier = Modifier.fillMaxSize(),
                url = item.uri,
                contentScale = ContentScale.Crop,
                contentDescription = item.displayName,
                isVideo = false,
            )
            if (item.isVideo) VideoBadge(Modifier.align(Alignment.BottomEnd))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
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
    }
}

@Composable
private fun ShareUploadMediaTile(
    item: SharedPreviewItem,
    onRemove: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Thumbnail(
            modifier = Modifier.fillMaxSize(),
            url = item.uri,
            contentScale = ContentScale.Crop,
            contentDescription = item.displayName,
            isVideo = false,
        )
        if (item.isVideo) VideoBadge(Modifier.align(Alignment.BottomStart))
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(drawable.ic_close),
                contentDescription = stringResource(string.close),
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun VideoBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(4.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(4.dp),
    ) {
        Icon(
            painter = painterResource(drawable.ic_videocam),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun ShareUploadSummary(phase: ShareUploadPhase.Ready) {
    val summary = mediaSummaryText(phase.items)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (summary.isNotEmpty()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (phase.skippedCount > 0) {
            Text(
                text = pluralStringResource(
                    plurals.unsupported_files_skipped,
                    phase.skippedCount,
                    phase.skippedCount,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun mediaSummaryText(items: ImmutableList<SharedPreviewItem>): String {
    val videos = items.count { it.isVideo }
    val photos = items.size - videos
    val totalSize = SharedIntentParser.formatByteSize(items.sumOf { it.sizeBytes })
    return buildList {
        if (photos > 0) add(pluralStringResource(plurals.x_photos, photos, photos))
        if (videos > 0) add(pluralStringResource(plurals.x_videos, videos, videos))
        if (totalSize.isNotEmpty() && items.size > 1) add(totalSize)
    }.joinToString(" • ")
}

@Composable
private fun ShareUploadReadyActions(
    itemCount: Int,
    onUpload: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
            Text(text = stringResource(string.cancel))
        }
        Button(onClick = onUpload, modifier = Modifier.weight(1f)) {
            val label = if (itemCount > 1) {
                pluralStringResource(plurals.upload_x_items, itemCount, itemCount)
            } else {
                stringResource(string.upload_now)
            }
            Text(text = label)
        }
    }
}
