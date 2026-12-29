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
package com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.RescanLocalServer
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SaveLocalServerUrl
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SavePublicServerUrl
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SettingsAction
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.SettingsState
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.icon.UhuruActionIcon
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.text.UhuruTextRow
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_refresh
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_save
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.active_server
import uhuruphotos_android.foundation.strings.api.generated.resources.local_server_url
import uhuruphotos_android.foundation.strings.api.generated.resources.public_server_url
import uhuruphotos_android.foundation.strings.api.generated.resources.save
import uhuruphotos_android.foundation.strings.api.generated.resources.server_rescan
import uhuruphotos_android.foundation.strings.api.generated.resources.server_scanning
import uhuruphotos_android.foundation.strings.api.generated.resources.server_using_local
import uhuruphotos_android.foundation.strings.api.generated.resources.server_using_public

@Composable
internal fun SettingsServer(
    state: SettingsState,
    action: (SettingsAction) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        UrlEditor(
            label = stringResource(string.local_server_url),
            value = state.localServerUrl,
            onSave = { action(SaveLocalServerUrl(it)) },
        )
        UrlEditor(
            label = stringResource(string.public_server_url),
            value = state.publicServerUrl,
            onSave = { action(SavePublicServerUrl(it)) },
        )
        ActiveServerStatus(state)
        SettingsOutlineButtonRow(
            enabled = !state.isServerScanning,
            buttonText = stringResource(string.server_rescan),
            icon = drawable.ic_refresh,
        ) {
            action(RescanLocalServer)
        }
    }
}

@Composable
private fun ActiveServerStatus(state: SettingsState) {
    when {
        state.isServerScanning -> UhuruTextRow(stringResource(string.server_scanning))
        state.isUsingLocalServer -> UhuruTextRow(stringResource(string.server_using_local))
        else -> UhuruTextRow(stringResource(string.server_using_public))
    }
    if (state.activeServerUrl.isNotBlank()) {
        UhuruTextRow("${stringResource(string.active_server)}: ${state.activeServerUrl}")
    }
}

@Composable
private fun UrlEditor(
    label: String,
    value: String,
    onSave: (String) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        OutlinedTextField(
            modifier = Modifier.weight(1f),
            label = { Text(label) },
            value = text,
            singleLine = true,
            onValueChange = { text = it },
        )
        UhuruActionIcon(
            onClick = { onSave(text) },
            icon = drawable.ic_save,
            contentDescription = stringResource(string.save),
        )
    }
}
