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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.plurals
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.cancel
import uhuruphotos_android.foundation.strings.api.generated.resources.unsupported_files_skipped
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_now
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_x_items
import uhuruphotos_android.foundation.strings.api.generated.resources.x_files
import uhuruphotos_android.foundation.strings.api.generated.resources.x_photos
import uhuruphotos_android.foundation.strings.api.generated.resources.x_videos

@Composable
internal fun ShareUploadBottomBar(
    phase: ShareUploadPhase,
    onUpload: () -> Unit,
    onCancel: () -> Unit,
) {
    when (phase) {
        is ShareUploadPhase.Ready -> ShareUploadReadyBottomBar(phase, onUpload, onCancel)
        is ShareUploadPhase.Staging -> ShareUploadStagingBottomBar(phase, onCancel)
        else -> Unit
    }
}

@Composable
private fun ShareUploadReadyBottomBar(
    phase: ShareUploadPhase.Ready,
    onUpload: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(tonalElevation = 3.dp) {
        Column {
            HorizontalDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShareUploadSummary(phase)
                ShareUploadReadyActions(phase.items.size, onUpload, onCancel)
            }
        }
    }
}

@Composable
private fun ShareUploadStagingBottomBar(
    phase: ShareUploadPhase.Staging,
    onCancel: () -> Unit,
) {
    val progress = if (phase.total > 0) {
        (phase.completed.toFloat() / phase.total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Surface(tonalElevation = 3.dp) {
        Column {
            HorizontalDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    strokeCap = StrokeCap.Round,
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onCancel) {
                        Text(text = stringResource(string.cancel))
                    }
                }
            }
        }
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
    val videos = items.count { it.isMedia && it.isVideo }
    val photos = items.count { it.isMedia && !it.isVideo }
    val files = items.count { !it.isMedia }
    val totalSize = SharedIntentParser.formatByteSize(items.sumOf { it.sizeBytes })
    return buildList {
        if (photos > 0) add(pluralStringResource(plurals.x_photos, photos, photos))
        if (videos > 0) add(pluralStringResource(plurals.x_videos, videos, videos))
        if (files > 0) add(pluralStringResource(plurals.x_files, files, files))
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
