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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_close
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_cloud_upload
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.cancel
import uhuruphotos_android.foundation.strings.api.generated.resources.close
import uhuruphotos_android.foundation.strings.api.generated.resources.no_supported_media_shared
import uhuruphotos_android.foundation.strings.api.generated.resources.open_uhuruphotos
import uhuruphotos_android.foundation.strings.api.generated.resources.preparing_upload
import uhuruphotos_android.foundation.strings.api.generated.resources.retry
import uhuruphotos_android.foundation.strings.api.generated.resources.sign_in_to_upload
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_error_checking
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_failed_to_prepare
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_not_allowed
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_to_uhuruphotos

@Composable
internal fun ShareUploadSheet(
    state: ShareUploadScreenState,
    onUpload: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canDismissOnScrim = state.phase !is ShareUploadPhase.Staging
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(
                enabled = canDismissOnScrim,
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ShareUploadHeader(onClose = onDismiss)
                HorizontalDivider()
                ShareUploadBody(
                    state = state,
                    onUpload = onUpload,
                    onRemoveItem = onRemoveItem,
                    onRetry = onRetry,
                    onOpenApp = onOpenApp,
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun ShareUploadHeader(onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(drawable.ic_cloud_upload),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
        Text(
            text = stringResource(string.upload_to_uhuruphotos),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose) {
            Icon(
                painter = painterResource(drawable.ic_close),
                contentDescription = stringResource(string.close),
            )
        }
    }
}

@Composable
private fun ShareUploadBody(
    state: ShareUploadScreenState,
    onUpload: () -> Unit,
    onRemoveItem: (String) -> Unit,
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
        is ShareUploadPhase.UploadUnavailable -> ShareUploadMessageBody(
            message = stringResource(
                if (phase.notAllowed) string.upload_not_allowed else string.upload_error_checking
            ),
            primaryLabel = if (phase.notAllowed) null else stringResource(string.retry),
            onPrimary = onRetry,
            onDismiss = onDismiss,
        )
        is ShareUploadPhase.Ready -> ShareUploadReadyBody(
            avatarState = state.avatarState,
            phase = phase,
            onRemoveItem = onRemoveItem,
            onUpload = onUpload,
            onDismiss = onDismiss,
        )
        is ShareUploadPhase.Staging -> ShareUploadStagingBody(
            phase = phase,
            onCancel = onDismiss,
        )
        ShareUploadPhase.Error -> ShareUploadMessageBody(
            message = stringResource(string.upload_failed_to_prepare),
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun ShareUploadLoadingBody() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ShareUploadStagingBody(
    phase: ShareUploadPhase.Staging,
    onCancel: () -> Unit,
) {
    val progress = if (phase.total > 0) {
        (phase.completed.toFloat() / phase.total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(string.preparing_upload, maxOf(phase.completed, 1), maxOf(phase.total, 1)),
            style = MaterialTheme.typography.bodyMedium,
        )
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

@Composable
private fun ShareUploadMessageBody(
    message: String,
    primaryLabel: String? = null,
    onPrimary: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = stringResource(string.close))
            }
            if (primaryLabel != null) {
                Button(
                    onClick = onPrimary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = primaryLabel)
                }
            }
        }
    }
}
