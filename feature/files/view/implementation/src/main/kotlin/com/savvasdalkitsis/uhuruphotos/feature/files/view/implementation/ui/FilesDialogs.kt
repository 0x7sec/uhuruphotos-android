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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ConfirmDelete
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ConfirmRename
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.CreateFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.DownloadFile
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.FilesAction
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenFile
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShareFile
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShowCreateFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShowDeleteDialog
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShowFileActions
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShowFileDetails
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShowRenameDialog
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleFabMenu
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_cloud_download
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_cloud_upload
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_delete
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_edit
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_folder
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_info
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_share
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.cancel
import uhuruphotos_android.foundation.strings.api.generated.resources.create
import uhuruphotos_android.foundation.strings.api.generated.resources.delete
import uhuruphotos_android.foundation.strings.api.generated.resources.delete_file_confirmation
import uhuruphotos_android.foundation.strings.api.generated.resources.details
import uhuruphotos_android.foundation.strings.api.generated.resources.download
import uhuruphotos_android.foundation.strings.api.generated.resources.folder_name
import uhuruphotos_android.foundation.strings.api.generated.resources.new_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.new_name
import uhuruphotos_android.foundation.strings.api.generated.resources.open_file
import uhuruphotos_android.foundation.strings.api.generated.resources.rename
import uhuruphotos_android.foundation.strings.api.generated.resources.share
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_files

@Composable
internal fun FilesDialogs(
    state: FilesState,
    onPickFiles: () -> Unit,
    action: (FilesAction) -> Unit,
) {
    if (state.showFabMenu) {
        FabActionDialog(
            onPickFiles = onPickFiles,
            onNewFolder = { action(ShowCreateFolder(true)) },
            onDismiss = { action(ToggleFabMenu(false)) },
        )
    }
    if (state.showCreateFolderDialog) {
        NameInputDialog(
            title = stringResource(string.new_folder),
            label = stringResource(string.folder_name),
            initialValue = "",
            confirmLabel = stringResource(string.create),
            onConfirm = { action(CreateFolder(it)) },
            onDismiss = { action(ShowCreateFolder(false)) },
        )
    }
    state.selectedForActions?.let { item ->
        FileActionsDialog(item, state.canMove, state.canDelete, action)
    }
    state.detailsTarget?.let { item ->
        FileDetailsDialog(
            item = item,
            onDismiss = { action(ShowFileDetails(null)) },
        )
    }
    state.renameTarget?.let { item ->
        NameInputDialog(
            title = stringResource(string.rename),
            label = stringResource(string.new_name),
            initialValue = item.name,
            confirmLabel = stringResource(string.rename),
            onConfirm = { action(ConfirmRename(item, it)) },
            onDismiss = { action(ShowRenameDialog(null)) },
        )
    }
    state.deleteTarget?.let { item ->
        DeleteFileDialog(
            item = item,
            onConfirm = { action(ConfirmDelete(item)) },
            onDismiss = { action(ShowDeleteDialog(null)) },
        )
    }
}

@Composable
private fun FabActionDialog(
    onPickFiles: () -> Unit,
    onNewFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(string.cancel)) }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ActionDialogRow(drawable.ic_cloud_upload, stringResource(string.upload_files), onPickFiles)
                ActionDialogRow(drawable.ic_folder, stringResource(string.new_folder), onNewFolder)
            }
        },
    )
}

@Composable
private fun FileActionsDialog(
    item: FileItemState,
    canMove: Boolean,
    canDelete: Boolean,
    action: (FilesAction) -> Unit,
) {
    val dismiss = { action(ShowFileActions(null)) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(item.name, maxLines = 2) },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = dismiss) { Text(stringResource(string.cancel)) }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ActionDialogRow(
                    icon = drawable.ic_folder,
                    label = stringResource(string.open_file),
                    onClick = {
                        dismiss()
                        if (item.isDirectory) action(OpenFolder(item.relativePath)) else action(OpenFile(item))
                    },
                )
                if (!item.isDirectory) {
                    ActionDialogRow(drawable.ic_cloud_download, stringResource(string.download)) {
                        action(DownloadFile(item))
                    }
                    ActionDialogRow(drawable.ic_share, stringResource(string.share)) {
                        action(ShareFile(item))
                    }
                }
                if (canMove) {
                    ActionDialogRow(drawable.ic_edit, stringResource(string.rename)) {
                        action(ShowRenameDialog(item))
                    }
                }
                if (canDelete) {
                    ActionDialogRow(drawable.ic_delete, stringResource(string.delete)) {
                        action(ShowDeleteDialog(item))
                    }
                }
                ActionDialogRow(drawable.ic_info, stringResource(string.details)) {
                    action(ShowFileDetails(item))
                }
            }
        },
    )
}

@Composable
private fun ActionDialogRow(
    icon: DrawableResource,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painter = painterResource(icon), contentDescription = null)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun NameInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(enabled = text.isNotBlank(), onClick = { onConfirm(text) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(string.cancel)) }
        },
    )
}

@Composable
private fun DeleteFileDialog(
    item: FileItemState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(string.delete)) },
        text = { Text(stringResource(string.delete_file_confirmation, item.name)) },
        confirmButton = {
            Button(onClick = onConfirm) { Text(stringResource(string.delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(string.cancel)) }
        },
    )
}
