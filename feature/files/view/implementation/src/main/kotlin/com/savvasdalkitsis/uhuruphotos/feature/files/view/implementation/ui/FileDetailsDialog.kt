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
package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileItemState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.plurals
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.close
import uhuruphotos_android.foundation.strings.api.generated.resources.details
import uhuruphotos_android.foundation.strings.api.generated.resources.file_detail_bytes
import uhuruphotos_android.foundation.strings.api.generated.resources.file_detail_file
import uhuruphotos_android.foundation.strings.api.generated.resources.file_detail_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.file_detail_items
import uhuruphotos_android.foundation.strings.api.generated.resources.file_detail_modified
import uhuruphotos_android.foundation.strings.api.generated.resources.file_detail_path
import uhuruphotos_android.foundation.strings.api.generated.resources.file_detail_type
import uhuruphotos_android.foundation.strings.api.generated.resources.files_root
import uhuruphotos_android.foundation.strings.api.generated.resources.location
import uhuruphotos_android.foundation.strings.api.generated.resources.sort_name
import uhuruphotos_android.foundation.strings.api.generated.resources.sort_size
import uhuruphotos_android.foundation.strings.api.generated.resources.x_items_in_folder

@Composable
internal fun FileDetailsDialog(
    item: FileItemState,
    onDismiss: () -> Unit,
) {
    val rows = buildDetailRows(item)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(string.details)) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(string.close))
            }
        },
        text = {
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rows.forEach { (label, value) ->
                        FileDetailRow(label = label, value = value)
                    }
                }
            }
        },
    )
}

@Composable
private fun buildDetailRows(item: FileItemState): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    rows += stringResource(string.sort_name) to item.name
    rows += stringResource(string.file_detail_type) to FileDetailsFormatter.formatType(
        isDirectory = item.isDirectory,
        extension = item.extension,
        folderLabel = stringResource(string.file_detail_folder),
        fileLabel = stringResource(string.file_detail_file),
    )
    if (item.isDirectory) {
        item.itemCount?.let { count ->
            rows += stringResource(string.file_detail_items) to pluralStringResource(plurals.x_items_in_folder, count, count)
        }
    } else {
        val (compact, exactBytes) = FileDetailsFormatter.formatDetailedSize(item.sizeBytes)
        val sizeValue = if (exactBytes != null) {
            stringResource(string.file_detail_bytes, compact, exactBytes)
        } else {
            compact
        }
        rows += stringResource(string.sort_size) to sizeValue
    }
    rows += stringResource(string.location) to FileDetailsFormatter.formatLocation(
        relativePath = item.relativePath,
        rootLabel = stringResource(string.files_root),
    )
    val modified = FileDetailsFormatter.formatModified(item.modifiedEpochSeconds)
    if (modified.isNotEmpty()) {
        rows += stringResource(string.file_detail_modified) to modified
    }
    rows += stringResource(string.file_detail_path) to FileDetailsFormatter.formatPath(item.relativePath)
    return rows
}

@Composable
private fun FileDetailRow(
    label: String,
    value: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
