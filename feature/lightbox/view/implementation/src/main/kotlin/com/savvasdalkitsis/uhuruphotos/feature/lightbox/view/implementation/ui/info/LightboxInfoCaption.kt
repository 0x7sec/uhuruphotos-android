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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.info

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.LightboxAction
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.SaveCaption
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_edit
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.add_a_caption
import uhuruphotos_android.foundation.strings.api.generated.resources.cancel
import uhuruphotos_android.foundation.strings.api.generated.resources.caption
import uhuruphotos_android.foundation.strings.api.generated.resources.edit
import uhuruphotos_android.foundation.strings.api.generated.resources.save

@Composable
internal fun LightboxInfoCaption(
    mediaItem: SingleMediaItemState,
    action: (LightboxAction) -> Unit,
) {
    if (mediaItem.id.findRemote == null) return
    val savedCaption = mediaItem.details.userCaption.orEmpty()
    var editing by remember(mediaItem.id) { mutableStateOf(false) }
    var draft by remember(mediaItem.id, savedCaption) { mutableStateOf(savedCaption) }
    var wasSaving by remember(mediaItem.id) { mutableStateOf(false) }

    LaunchedEffect(mediaItem.savingCaption) {
        if (wasSaving && !mediaItem.savingCaption) {
            editing = false
        }
        wasSaving = mediaItem.savingCaption
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CaptionHeaderRow(
                editing = editing,
                onEditClick = {
                    draft = savedCaption
                    editing = true
                },
            )
            if (editing) {
                CaptionEditor(
                    draft = draft,
                    saving = mediaItem.savingCaption,
                    onDraftChange = { draft = it },
                    onCancel = {
                        draft = savedCaption
                        editing = false
                    },
                    onSave = { action(SaveCaption(mediaItem, draft)) },
                )
            } else {
                CaptionViewer(
                    caption = savedCaption,
                    onClick = {
                        draft = savedCaption
                        editing = true
                    },
                )
            }
        }
    }
}

@Composable
private fun CaptionHeaderRow(
    editing: Boolean,
    onEditClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(string.caption),
            style = MaterialTheme.typography.titleMedium,
        )
        if (!editing) {
            IconButton(onClick = onEditClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    painter = painterResource(drawable.ic_edit),
                    contentDescription = stringResource(string.edit),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun CaptionViewer(
    caption: String,
    onClick: () -> Unit,
) {
    val isEmpty = caption.isBlank()
    Text(
        text = if (isEmpty) stringResource(string.add_a_caption) else caption,
        style = MaterialTheme.typography.bodyLarge,
        color = if (isEmpty) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    )
}

@Composable
private fun CaptionEditor(
    draft: String,
    saving: Boolean,
    onDraftChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            enabled = !saving,
            placeholder = { Text(stringResource(string.add_a_caption)) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(enabled = !saving, onClick = onCancel) {
                Text(stringResource(string.cancel))
            }
            Button(enabled = !saving, onClick = onSave) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(stringResource(string.save))
                }
            }
        }
    }
}
