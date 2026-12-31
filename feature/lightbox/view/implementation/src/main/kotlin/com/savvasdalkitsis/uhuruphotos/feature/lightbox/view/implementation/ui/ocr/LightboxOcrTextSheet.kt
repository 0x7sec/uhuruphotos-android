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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.CopyOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.HideOcrTextSheet
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.LightboxAction
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.OpenOcrEntity
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.SaveCaption
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.seam.actions.ShareOcrText
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.SingleMediaItemState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_copy
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_open_in_new
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_share
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.call_number
import uhuruphotos_android.foundation.strings.api.generated.resources.copy_all
import uhuruphotos_android.foundation.strings.api.generated.resources.open_link
import uhuruphotos_android.foundation.strings.api.generated.resources.send_email
import uhuruphotos_android.foundation.strings.api.generated.resources.share
import uhuruphotos_android.foundation.strings.api.generated.resources.text_in_photo
import uhuruphotos_android.foundation.strings.api.generated.resources.use_as_caption

internal const val OCR_ENTITY_CHIP_ROW_TAG = "ocr_entity_chip_row"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LightboxOcrTextSheet(
    mediaItem: SingleMediaItemState,
    action: (LightboxAction) -> Unit,
) {
    val ocr = mediaItem.details.ocr ?: return
    if (!ocr.hasText) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { action(HideOcrTextSheet) },
        sheetState = sheetState,
    ) {
        LightboxOcrTextSheetContent(
            fullText = ocr.fullText,
            canSaveCaption = mediaItem.id.findRemote != null,
            onCopyAll = { action(CopyOcrText(ocr.fullText)) },
            onShare = { action(ShareOcrText(ocr.fullText)) },
            onOpenEntity = { action(OpenOcrEntity(it)) },
            onUseAsCaption = {
                action(SaveCaption(mediaItem, ocr.fullText))
                action(HideOcrTextSheet)
            },
        )
    }
}

@Composable
internal fun LightboxOcrTextSheetContent(
    fullText: String,
    canSaveCaption: Boolean,
    onCopyAll: () -> Unit,
    onShare: () -> Unit,
    onOpenEntity: (String) -> Unit,
    onUseAsCaption: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entities = remember(fullText) { OcrEntityExtractor.extract(fullText) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OcrSheetHeader(
            onCopyAll = onCopyAll,
            onShare = onShare,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (entities.isNotEmpty()) {
            OcrEntityChipRow(entities = entities, onOpenEntity = onOpenEntity)
        }
        OcrSelectableTextCard(
            fullText = fullText,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 20.dp),
        )
        if (canSaveCaption) {
            OutlinedButton(
                onClick = onUseAsCaption,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(text = stringResource(string.use_as_caption))
            }
        }
    }
}

@Composable
private fun OcrSheetHeader(
    onCopyAll: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(string.text_in_photo),
            style = MaterialTheme.typography.titleLarge,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onShare) {
                Icon(
                    painter = painterResource(drawable.ic_share),
                    contentDescription = stringResource(string.share),
                    modifier = Modifier.size(20.dp),
                )
            }
            FilledTonalButton(onClick = onCopyAll) {
                Icon(
                    painter = painterResource(drawable.ic_copy),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(string.copy_all),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@Composable
internal fun OcrEntityChipRow(
    entities: List<OcrEntity>,
    onOpenEntity: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(OCR_ENTITY_CHIP_ROW_TAG),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 2.dp),
    ) {
        items(entities, key = { it.actionUri }) { entity ->
            OcrEntityChip(entity = entity, onOpenEntity = onOpenEntity)
        }
    }
}

@Composable
private fun OcrEntityChip(
    entity: OcrEntity,
    onOpenEntity: (String) -> Unit,
) {
    val prefix = when (entity.type) {
        OcrEntityType.URL -> stringResource(string.open_link)
        OcrEntityType.EMAIL -> stringResource(string.send_email)
        OcrEntityType.PHONE -> stringResource(string.call_number)
    }
    val singleLineLabel = entity.displayLabel
        .replace('\r', ' ')
        .replace('\n', ' ')
        .trim()
    AssistChip(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .widthIn(max = 260.dp),
        onClick = { onOpenEntity(entity.actionUri) },
        leadingIcon = {
            Icon(
                painter = painterResource(drawable.ic_open_in_new),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        },
        label = {
            Text(
                text = "$prefix: $singleLineLabel",
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
private fun OcrSelectableTextCard(
    fullText: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp, max = 360.dp),
    ) {
        SelectionContainer {
            Text(
                text = fullText,
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = 24.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            )
        }
    }
}
