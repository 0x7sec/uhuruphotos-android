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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_close
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_videocam
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.close
import uhuruphotos_android.foundation.strings.api.generated.resources.local_server
import uhuruphotos_android.foundation.strings.api.generated.resources.public_server

@Composable
internal fun ShareUploadReadyContent(
    avatarState: AvatarState,
    phase: ShareUploadPhase.Ready,
    onRemoveItem: (String) -> Unit,
    onChooseFolder: () -> Unit,
) {
    if (!phase.hasOtherFiles) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShareUploadAccountCard(avatarState)
            ShareUploadMediaOnlySection(
                items = phase.items,
                onRemoveItem = onRemoveItem,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    } else {
        ShareUploadFilesListSection(
            avatarState = avatarState,
            phase = phase,
            onRemoveItem = onRemoveItem,
            onChooseFolder = onChooseFolder,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
internal fun ShareUploadAccountCard(avatarState: AvatarState) {
    val serverLabel = when (avatarState.serverKind) {
        ServerKindState.LOCAL -> string.local_server
        ServerKindState.PUBLIC -> string.public_server
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UhuruAvatar(state = avatarState, size = 44.dp)
            Column(modifier = Modifier.weight(1f)) {
                if (avatarState.userFullName.isNotBlank()) {
                    Text(
                        text = avatarState.userFullName,
                        style = MaterialTheme.typography.titleMedium,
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
}

@Composable
private fun ShareUploadMediaOnlySection(
    items: ImmutableList<SharedPreviewItem>,
    onRemoveItem: (String) -> Unit,
    modifier: Modifier,
) {
    if (items.size == 1) {
        ShareUploadSinglePreview(items.first(), modifier)
    } else {
        val columns = if (items.size == 2) 2 else 3
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items, key = { it.uri }) { item ->
                ShareUploadMediaTile(item = item, onRemove = { onRemoveItem(item.uri) })
            }
        }
    }
}

@Composable
private fun ShareUploadSinglePreview(
    item: SharedPreviewItem,
    modifier: Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Thumbnail(
                modifier = Modifier.fillMaxSize(),
                url = item.uri,
                contentScale = ContentScale.Fit,
                contentDescription = item.displayName,
                isVideo = false,
            )
            if (item.isVideo) VideoBadge(Modifier.align(Alignment.BottomEnd))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
            .fillMaxWidth()
            .aspectRatio(1f)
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
                .padding(6.dp)
                .size(24.dp)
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
            .padding(6.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(5.dp),
    ) {
        Icon(
            painter = painterResource(drawable.ic_videocam),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(14.dp),
        )
    }
}
