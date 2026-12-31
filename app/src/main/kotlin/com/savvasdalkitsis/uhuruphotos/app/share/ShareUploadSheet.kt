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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_close
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_cloud_upload
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.close
import uhuruphotos_android.foundation.strings.api.generated.resources.files_not_configured
import uhuruphotos_android.foundation.strings.api.generated.resources.no_supported_media_shared
import uhuruphotos_android.foundation.strings.api.generated.resources.open_uhuruphotos
import uhuruphotos_android.foundation.strings.api.generated.resources.preparing_upload
import uhuruphotos_android.foundation.strings.api.generated.resources.retry
import uhuruphotos_android.foundation.strings.api.generated.resources.sign_in_to_upload
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_error_checking
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_failed_to_prepare
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_not_allowed
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_to_uhuruphotos
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_to_up_files

@Composable
internal fun ShareUploadSheet(
    state: ShareUploadScreenState,
    onUpload: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit,
    folderPickerCallbacks: ShareFolderPickerCallbacks = ShareFolderPickerCallbacks(),
) {
    if (state.folderPicker.isOpen) {
        ShareFolderPickerScreen(state = state.folderPicker, callbacks = folderPickerCallbacks)
        return
    }
    val filesOnly = (state.phase as? ShareUploadPhase.Ready)?.isFilesOnly == true
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { ShareUploadTopBar(filesOnly = filesOnly, onClose = onDismiss) },
        bottomBar = {
            ShareUploadBottomBar(
                phase = state.phase,
                onUpload = onUpload,
                onCancel = onDismiss,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            ShareUploadBody(
                state = state,
                onRemoveItem = onRemoveItem,
                onChooseFolder = folderPickerCallbacks.onOpen,
                onRetry = onRetry,
                onOpenApp = onOpenApp,
                onDismiss = onDismiss,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareUploadTopBar(
    filesOnly: Boolean,
    onClose: () -> Unit,
) {
    Column {
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(drawable.ic_cloud_upload),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(
                            if (filesOnly) string.upload_to_up_files else string.upload_to_uhuruphotos
                        ),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(drawable.ic_close),
                        contentDescription = stringResource(string.close),
                    )
                }
            },
        )
        HorizontalDivider()
    }
}

@Composable
private fun ShareUploadBody(
    state: ShareUploadScreenState,
    onRemoveItem: (String) -> Unit,
    onChooseFolder: () -> Unit,
    onRetry: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (val phase = state.phase) {
        ShareUploadPhase.Loading -> ShareUploadLoadingBody()
        ShareUploadPhase.NoSupportedMedia -> ShareUploadMessageBody(
            message = stringResource(string.no_supported_media_shared),
            onDismiss = onDismiss,
        )
        ShareUploadPhase.NotSignedIn -> ShareUploadMessageBody(
            message = stringResource(string.sign_in_to_upload),
            primaryLabel = stringResource(string.open_uhuruphotos),
            onPrimary = onOpenApp,
            onDismiss = onDismiss,
        )
        ShareUploadPhase.FilesUnavailable -> ShareUploadMessageBody(
            message = stringResource(string.files_not_configured),
            onDismiss = onDismiss,
        )
        is ShareUploadPhase.UploadUnavailable -> ShareUploadMessageBody(
            message = stringResource(
                if (phase.notAllowed) string.upload_not_allowed else string.upload_error_checking
            ),
            primaryLabel = if (phase.notAllowed) null else stringResource(string.retry),
            onPrimary = onRetry,
            onDismiss = onDismiss,
        )
        is ShareUploadPhase.Ready -> ShareUploadReadyContent(
            avatarState = state.avatarState,
            phase = phase,
            onRemoveItem = onRemoveItem,
            onChooseFolder = onChooseFolder,
        )
        is ShareUploadPhase.Staging -> ShareUploadStagingContent(phase)
        ShareUploadPhase.Error -> ShareUploadMessageBody(
            message = stringResource(string.upload_failed_to_prepare),
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun ShareUploadLoadingBody() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ShareUploadStagingContent(phase: ShareUploadPhase.Staging) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Icon(
            painter = painterResource(drawable.ic_cloud_upload),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = stringResource(
                string.preparing_upload,
                maxOf(phase.completed, 1),
                maxOf(phase.total, 1),
            ),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ShareUploadMessageBody(
    message: String,
    primaryLabel: String? = null,
    onPrimary: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Icon(
            painter = painterResource(drawable.ic_cloud_upload),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text(text = stringResource(string.close))
            }
            if (primaryLabel != null) {
                Button(onClick = onPrimary, modifier = Modifier.weight(1f)) {
                    Text(text = primaryLabel)
                }
            }
        }
    }
}
