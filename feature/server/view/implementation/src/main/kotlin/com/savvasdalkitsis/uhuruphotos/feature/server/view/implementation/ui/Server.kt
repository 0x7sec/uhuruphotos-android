/*
Copyright 2022 Savvas Dalkitsis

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
package com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imeNestedScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.actions.ChangeRememberCredentials
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.actions.DismissHelpDialog
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.actions.Login
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.actions.SendLogsClick
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.actions.ServerAction
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.actions.ShowHelp
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.actions.TakeUserToLibrePhotosWebsite
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.PreviewAppTheme
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.layout.plus
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.UhuruFullLoading
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.button.ToggleableButtonWithIcon
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.button.UhuruIconOutlineButton
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.dialogs.OkDialog
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.icon.UhuruActionIcon
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.icon.UhuruIcon
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.scaffold.UhuruScaffold
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.scaffold.UhuruUpNavButton
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_feedback
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_help
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_lock_add
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.help
import uhuruphotos_android.foundation.strings.api.generated.resources.libre_photos_description
import uhuruphotos_android.foundation.strings.api.generated.resources.libre_photos_server
import uhuruphotos_android.foundation.strings.api.generated.resources.login
import uhuruphotos_android.foundation.strings.api.generated.resources.login_to_server
import uhuruphotos_android.foundation.strings.api.generated.resources.remember_credentials
import uhuruphotos_android.foundation.strings.api.generated.resources.send_feedback_with_logs
import uhuruphotos_android.foundation.strings.api.generated.resources.take_me_to_website

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Server(
    state: ServerState,
    action: (ServerAction) -> Unit = {},
) {
    UhuruScaffold(
        modifier = Modifier
            .imeNestedScroll(),
        title = { Text(stringResource(string.libre_photos_server))},
        navigationIcon = { UhuruUpNavButton() },
        actionBarContent = {
            UhuruActionIcon(
                onClick = { action(ShowHelp) },
                icon = drawable.ic_help,
                contentDescription = stringResource(string.help)
            )
        }
    ) { contentPadding ->
        if (state.isLoading) {
            UhuruFullLoading()
        } else {
            Column(
                modifier = Modifier
                    .padding(contentPadding + PaddingValues(horizontal = 8.dp))
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(modifier = Modifier.weight(1f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        modifier = Modifier.padding(bottom = 8.dp),
                        text = stringResource(string.login_to_server)
                    )
                    UsernameField(state, action)
                    PasswordField(state, action)
                    ToggleableButtonWithIcon(
                        modifier = Modifier
                            .padding(vertical = 8.dp),
                        icon = drawable.ic_lock_add,
                        text = stringResource(string.remember_credentials),
                        checked = state.rememberCredentials,
                    ) {
                        action(ChangeRememberCredentials(it))
                    }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = state.allowLogin,
                        onClick = { action(Login(
                            rememberCredentials = state.rememberCredentials,
                        )) }
                    ) {
                        Text(stringResource(string.login))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    EnableLoggingCheckbox(state, action)
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { action(SendLogsClick) }
                    ) {
                        UhuruIcon(
                            icon = drawable.ic_feedback,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(string.send_feedback_with_logs))
                    }
                }
            }
            if (state.showUnsecureServerConfirmation) {
                UnsecuredServerConfirmationDialog(state.currentUrl, action, state)
            }
            if (state.showHelpDialog) {
                OkDialog(
                    title = stringResource(string.help),
                    onDismiss = { action(DismissHelpDialog) },
                ) {
                    Text(stringResource(string.libre_photos_description))
                    UhuruIconOutlineButton(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        icon = drawable.ic_help,
                        text = stringResource(string.take_me_to_website),
                    ) {
                        action(TakeUserToLibrePhotosWebsite)
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun ServerPreview() {
    PreviewAppTheme {
        Server(state = ServerState(
            password = "pass",
            isLoggingEnabled = true,
            currentUrl = "http://librephotos.server",
            showUnsecureServerConfirmation = false,
            username = "username",
            allowLogin = true,
            passwordVisible = false,
        ))
    }
}

@Preview
@Composable
private fun ServerPreviewWithHelp() {
    PreviewAppTheme {
        Server(state = ServerState(
            password = "pass",
            isLoggingEnabled = true,
            currentUrl = "http://librephotos.server",
            showUnsecureServerConfirmation = false,
            username = "username",
            allowLogin = true,
            passwordVisible = false,
            showHelpDialog = true,
        ))
    }
}
