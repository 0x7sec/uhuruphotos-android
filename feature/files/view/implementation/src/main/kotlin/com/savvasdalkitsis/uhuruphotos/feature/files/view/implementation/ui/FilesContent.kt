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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.FilesAction
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenServerSetup
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.Refresh
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FileUploadItemState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesAvailabilityState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.UhuruFullLoading
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_cloud_off
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_cloud_upload
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.plurals
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.empty_folder
import uhuruphotos_android.foundation.strings.api.generated.resources.files_not_configured
import uhuruphotos_android.foundation.strings.api.generated.resources.files_root
import uhuruphotos_android.foundation.strings.api.generated.resources.files_server_unreachable
import uhuruphotos_android.foundation.strings.api.generated.resources.files_sign_in_required
import uhuruphotos_android.foundation.strings.api.generated.resources.login
import uhuruphotos_android.foundation.strings.api.generated.resources.no_search_results
import uhuruphotos_android.foundation.strings.api.generated.resources.retry
import uhuruphotos_android.foundation.strings.api.generated.resources.uploading_x_files

@Composable
internal fun FilesBody(
    contentPadding: PaddingValues,
    state: FilesState,
    action: (FilesAction) -> Unit,
) {
    when {
        state.isLoading && state.entries.isEmpty() -> UhuruFullLoading()
        state.availability == FilesAvailabilityState.UNAVAILABLE -> FilesStatusView(
            message = stringResource(string.files_not_configured),
        )
        state.availability == FilesAvailabilityState.UNAUTHENTICATED -> FilesStatusView(
            message = stringResource(string.files_sign_in_required),
            actionLabel = stringResource(string.login),
            onAction = { action(OpenServerSetup) },
        )
        state.availability == FilesAvailabilityState.OFFLINE -> FilesStatusView(
            message = stringResource(string.files_server_unreachable),
            actionLabel = stringResource(string.retry),
            onAction = { action(Refresh) },
        )
        else -> FilesAvailableBody(contentPadding, state, action)
    }
}

@Composable
private fun FilesAvailableBody(
    contentPadding: PaddingValues,
    state: FilesState,
    action: (FilesAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        if (!state.searchActive) {
            FilesBreadcrumbBar(state.currentPath) { target -> action(OpenFolder(target)) }
        }
        if (state.activeUploads.isNotEmpty()) {
            FilesActiveUploadsBanner(state.activeUploads)
        }
        if (state.entries.isEmpty()) {
            val emptyMessage = if (state.searchActive) {
                stringResource(string.no_search_results)
            } else {
                stringResource(string.empty_folder)
            }
            FilesStatusView(message = emptyMessage)
        } else if (state.isGridView) {
            FilesGrid(state.entries, contentPadding.calculateBottomPadding(), action)
        } else {
            FilesList(state.entries, contentPadding.calculateBottomPadding(), action)
        }
    }
}

@Composable
private fun FilesBreadcrumbBar(
    currentPath: String,
    onNavigate: (String) -> Unit,
) {
    val segments = currentPath.split('/').filter { it.isNotEmpty() }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item("root") {
            TextButton(onClick = { onNavigate("") }) {
                Text(stringResource(string.files_root))
            }
        }
        segments.forEachIndexed { index, segment ->
            val path = segments.take(index + 1).joinToString("/")
            item(path) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { onNavigate(path) }) {
                        Text(segment, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesActiveUploadsBanner(uploads: ImmutableList<FileUploadItemState>) {
    val active = uploads.firstOrNull { it.isUploading } ?: uploads.first()
    Surface(
        tonalElevation = 2.dp,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(drawable.ic_cloud_upload),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = pluralStringResource(plurals.uploading_x_files, uploads.size, uploads.size) +
                        " • ${active.fileName}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LinearProgressIndicator(
                progress = { active.progressPercent },
                modifier = Modifier.fillMaxWidth(),
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun FilesStatusView(
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Icon(
            painter = painterResource(drawable.ic_cloud_off),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null) {
            Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
