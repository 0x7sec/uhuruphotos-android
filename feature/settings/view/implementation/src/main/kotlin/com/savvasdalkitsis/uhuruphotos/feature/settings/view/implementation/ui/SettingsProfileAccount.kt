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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.UhuruAvatar
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SaveProfileDetails
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SettingsAction
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.UploadProfilePicture
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.SettingsState
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.validation.ProfileValidator
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_photo
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.avatar_max_size_hint
import uhuruphotos_android.foundation.strings.api.generated.resources.change_photo
import uhuruphotos_android.foundation.strings.api.generated.resources.current_password
import uhuruphotos_android.foundation.strings.api.generated.resources.current_password_hint
import uhuruphotos_android.foundation.strings.api.generated.resources.email
import uhuruphotos_android.foundation.strings.api.generated.resources.first_name
import uhuruphotos_android.foundation.strings.api.generated.resources.invalid_email
import uhuruphotos_android.foundation.strings.api.generated.resources.last_name
import uhuruphotos_android.foundation.strings.api.generated.resources.save_profile

@Composable
internal fun SettingsProfileAccount(
    state: SettingsState,
    action: (SettingsAction) -> Unit,
) {
    val profile = state.profileState
    var firstName by remember(profile.firstName) { mutableStateOf(profile.firstName) }
    var lastName by remember(profile.lastName) { mutableStateOf(profile.lastName) }
    var email by remember(profile.email) { mutableStateOf(profile.email) }
    var currentPassword by remember(profile.email) { mutableStateOf("") }

    val emailChanged = email.trim() != profile.email.trim()
    val emailValid = ProfileValidator.isValidEmail(email)
    val dirty = firstName.trim() != profile.firstName.trim() ||
        lastName.trim() != profile.lastName.trim() ||
        emailChanged
    val canSave = dirty && emailValid && (!emailChanged || currentPassword.isNotEmpty()) && !profile.isSavingProfile

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ProfileAvatarRow(
            avatarState = state.avatarState,
            isUploading = profile.isUploadingAvatar,
            onImagePicked = { action(UploadProfilePicture(it)) },
        )
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = firstName,
            onValueChange = { firstName = it },
            label = { Text(stringResource(string.first_name)) },
            singleLine = true,
        )
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = lastName,
            onValueChange = { lastName = it },
            label = { Text(stringResource(string.last_name)) },
            singleLine = true,
        )
        ProfileEmailField(
            email = email,
            isValid = emailValid,
            onEmailChange = { email = it },
        )
        if (emailChanged) {
            ProfilePasswordInput(
                label = stringResource(string.current_password),
                value = currentPassword,
                supportingText = stringResource(string.current_password_hint),
                onValueChange = { currentPassword = it },
            )
        }
        ProfileErrorText(profile.profileError)
        ProfileSubmitButton(
            label = stringResource(string.save_profile),
            enabled = canSave,
            isBusy = profile.isSavingProfile,
            onClick = { action(SaveProfileDetails(firstName, lastName, email, currentPassword)) },
        )
    }
}

@Composable
private fun ProfileAvatarRow(
    avatarState: AvatarState,
    isUploading: Boolean,
    onImagePicked: (String) -> Unit,
) {
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onImagePicked(uri.toString())
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        UhuruAvatar(state = avatarState, size = 64.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(
                enabled = !isUploading,
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            ) {
                if (isUploading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        painter = painterResource(drawable.ic_photo),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(string.change_photo))
            }
            Text(
                text = stringResource(string.avatar_max_size_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProfileEmailField(
    email: String,
    isValid: Boolean,
    onEmailChange: (String) -> Unit,
) {
    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(),
        value = email,
        onValueChange = onEmailChange,
        label = { Text(stringResource(string.email)) },
        singleLine = true,
        isError = !isValid,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        supportingText = if (!isValid) {
            { Text(stringResource(string.invalid_email)) }
        } else {
            null
        },
    )
}

@Composable
internal fun ProfileErrorText(error: String?) {
    if (!error.isNullOrBlank()) {
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
internal fun ProfileSubmitButton(
    label: String,
    enabled: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit,
) {
    Button(
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        onClick = onClick,
    ) {
        if (isBusy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(label)
    }
}
