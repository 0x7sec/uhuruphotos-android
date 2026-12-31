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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_arrow_up
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_close
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.plurals
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.cancel
import uhuruphotos_android.foundation.strings.api.generated.resources.close
import uhuruphotos_android.foundation.strings.api.generated.resources.create
import uhuruphotos_android.foundation.strings.api.generated.resources.file_operation_failed
import uhuruphotos_android.foundation.strings.api.generated.resources.files_root
import uhuruphotos_android.foundation.strings.api.generated.resources.folder_name
import uhuruphotos_android.foundation.strings.api.generated.resources.new_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.no_subfolders
import uhuruphotos_android.foundation.strings.api.generated.resources.retry
import uhuruphotos_android.foundation.strings.api.generated.resources.select_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.use_this_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.x_items_in_folder

internal data class ShareFolderPickerCallbacks(
    val onOpen: () -> Unit = {},
    val onBrowse: (String) -> Unit = {},
    val onNavigateUp: () -> Unit = {},
    val onShowCreateFolder: (Boolean) -> Unit = {},
    val onCreateFolder: (String) -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onClose: () -> Unit = {},
)

@Composable
internal fun ShareFolderPickerScreen(
    state: ShareFolderPickerState,
    callbacks: ShareFolderPickerCallbacks,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FolderPickerTopBar(state.currentPath.isNotEmpty(), callbacks) },
        bottomBar = { FolderPickerBottomBar(state.currentPath, callbacks) },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            FolderPickerBreadcrumbs(state.currentPath, callbacks.onBrowse)
            HorizontalDivider()
            FolderPickerBody(state, callbacks)
        }
    }
    if (state.showCreateFolderDialog) {
        CreateFolderPromptDialog(
            onConfirm = callbacks.onCreateFolder,
            onDismiss = { callbacks.onShowCreateFolder(false) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderPickerTopBar(
    hasParent: Boolean,
    callbacks: ShareFolderPickerCallbacks,
) {
    Column {
        TopAppBar(
            title = { Text(text = stringResource(string.select_folder)) },
            navigationIcon = {
                IconButton(onClick = callbacks.onNavigateUp) {
                    Icon(
                        painter = painterResource(if (hasParent) drawable.ic_arrow_up else drawable.ic_close),
                        contentDescription = stringResource(string.close),
                    )
                }
            },
            actions = {
                TextButton(onClick = { callbacks.onShowCreateFolder(true) }) {
                    Text(text = stringResource(string.new_folder))
                }
            },
        )
        HorizontalDivider()
    }
}

@Composable
private fun FolderPickerBreadcrumbs(currentPath: String, onBrowse: (String) -> Unit) {
    val segments = currentPath.split('/').filter { it.isNotEmpty() }
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item("root") {
            TextButton(onClick = { onBrowse("") }) { Text(text = stringResource(string.files_root)) }
        }
        segments.forEachIndexed { index, segment ->
            val target = segments.take(index + 1).joinToString("/")
            item(target) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { onBrowse(target) }) {
                        Text(segment, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderPickerBody(state: ShareFolderPickerState, callbacks: ShareFolderPickerCallbacks) {
    when {
        state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        state.hasError -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Text(text = stringResource(string.file_operation_failed))
            Button(onClick = { callbacks.onBrowse(state.currentPath) }) {
                Text(text = stringResource(string.retry))
            }
        }
        state.folders.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = stringResource(string.no_subfolders), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(state.folders, key = { it.relativePath }) { folder ->
                FolderPickerRow(folder) { callbacks.onBrowse(folder.relativePath) }
            }
        }
    }
}

@Composable
private fun FolderPickerRow(folder: ShareFolderEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painter = painterResource(drawable.ic_folder),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = folder.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            folder.itemCount?.let { count ->
                Text(
                    text = pluralStringResource(plurals.x_items_in_folder, count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FolderPickerBottomBar(currentPath: String, callbacks: ShareFolderPickerCallbacks) {
    val rootLabel = stringResource(string.files_root)
    val displayPath = if (currentPath.isEmpty()) rootLabel else "$rootLabel / ${currentPath.replace("/", " / ")}"
    Surface(tonalElevation = 3.dp) {
        Column {
            HorizontalDivider()
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = displayPath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = callbacks.onClose, modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(string.cancel))
                    }
                    Button(onClick = callbacks.onConfirm, modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(string.use_this_folder))
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateFolderPromptDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(string.new_folder)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(text = stringResource(string.folder_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onConfirm(name) }) { Text(text = stringResource(string.create)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(string.cancel)) }
        },
    )
}
