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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.ocr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.CopyOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ExitOcrOverlay
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.LightboxAction
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ShareOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ShowOcrTextSheet
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ToggleSelectAllOcrBlocks
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_article
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_close
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_copy
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_select_all
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_share
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.all_text
import uhuruphotos_android.foundation.strings.api.generated.resources.clear_selection
import uhuruphotos_android.foundation.strings.api.generated.resources.copy_all
import uhuruphotos_android.foundation.strings.api.generated.resources.copy_text
import uhuruphotos_android.foundation.strings.api.generated.resources.done
import uhuruphotos_android.foundation.strings.api.generated.resources.ocr_selected_count
import uhuruphotos_android.foundation.strings.api.generated.resources.select_all
import uhuruphotos_android.foundation.strings.api.generated.resources.share

@Composable
internal fun LightboxOcrActionBar(
    selectedCount: Int,
    totalBlocks: Int,
    action: (LightboxAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val allSelected = totalBlocks > 0 && selectedCount >= totalBlocks
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OcrCopyPrimaryButton(
                    selectedCount = selectedCount,
                    totalBlocks = totalBlocks,
                    onClick = { action(CopyOcrText()) },
                )
                OcrBarChip(
                    icon = drawable.ic_select_all,
                    label = stringResource(if (allSelected) string.clear_selection else string.select_all),
                    onClick = { action(ToggleSelectAllOcrBlocks) },
                )
                OcrBarChip(
                    icon = drawable.ic_share,
                    label = stringResource(string.share),
                    onClick = { action(ShareOcrText()) },
                )
                OcrBarChip(
                    icon = drawable.ic_article,
                    label = stringResource(string.all_text),
                    onClick = { action(ShowOcrTextSheet) },
                )
                OcrBarChip(
                    icon = drawable.ic_close,
                    label = stringResource(string.done),
                    onClick = { action(ExitOcrOverlay) },
                )
            }
        }
    }
}

@Composable
private fun OcrCopyPrimaryButton(
    selectedCount: Int,
    totalBlocks: Int,
    onClick: () -> Unit,
) {
    val copyLabel = if (selectedCount > 0) {
        "${stringResource(string.copy_text)} (${stringResource(string.ocr_selected_count, selectedCount, totalBlocks)})"
    } else {
        stringResource(string.copy_all)
    }
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
    ) {
        Icon(
            painter = painterResource(drawable.ic_copy),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = copyLabel,
            modifier = Modifier.padding(start = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun OcrBarChip(
    icon: DrawableResource,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
