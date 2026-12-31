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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.CopyOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.LightboxAction
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ShowOcrTextSheet
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_copy
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_text_select
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.copy_all
import uhuruphotos_android.foundation.strings.api.generated.resources.select_on_photo
import uhuruphotos_android.foundation.strings.api.generated.resources.text_in_photo
import uhuruphotos_android.foundation.strings.api.generated.resources.view_all

@Composable
internal fun LightboxInfoOcr(
    mediaItem: SingleMediaItemState,
    action: (LightboxAction) -> Unit,
    onSelectOnPhoto: () -> Unit = {},
) {
    if (!mediaItem.hasOcrText) return
    val ocr = mediaItem.details.ocr ?: return
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InfoOcrHeader(onCopy = { action(CopyOcrText(ocr.fullText)) })
            Text(
                text = ocr.fullText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { action(ShowOcrTextSheet) },
            )
            InfoOcrFooter(
                hasBlocks = mediaItem.hasOcrBlocks,
                onViewAll = { action(ShowOcrTextSheet) },
                onSelectOnPhoto = onSelectOnPhoto,
            )
        }
    }
}

@Composable
private fun InfoOcrHeader(onCopy: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(string.text_in_photo),
            style = MaterialTheme.typography.titleMedium,
        )
        IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
            Icon(
                painter = painterResource(drawable.ic_copy),
                contentDescription = stringResource(string.copy_all),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun InfoOcrFooter(
    hasBlocks: Boolean,
    onViewAll: () -> Unit,
    onSelectOnPhoto: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onViewAll) {
            Text(text = stringResource(string.view_all))
        }
        if (hasBlocks) {
            FilledTonalButton(onClick = onSelectOnPhoto) {
                Icon(
                    painter = painterResource(drawable.ic_text_select),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(string.select_on_photo),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}
