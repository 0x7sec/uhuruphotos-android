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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.ChangeUserPassword
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SettingsAction
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.SettingsState
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.validation.PasswordPolicyCheck
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.validation.ProfileValidator
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.icon.UhuruActionIcon
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.icons.api.generated.resources.Res.drawable
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_check_circle
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_invisible
import uhuruphotos_android.foundation.icons.api.generated.resources.ic_visible
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.change_password
import uhuruphotos_android.foundation.strings.api.generated.resources.confirm_new_password
import uhuruphotos_android.foundation.strings.api.generated.resources.current_password
import uhuruphotos_android.foundation.strings.api.generated.resources.current_password_hint
import uhuruphotos_android.foundation.strings.api.generated.resources.hide_password
import uhuruphotos_android.foundation.strings.api.generated.resources.new_password
import uhuruphotos_android.foundation.strings.api.generated.resources.password_policy_min_length
import uhuruphotos_android.foundation.strings.api.generated.resources.password_policy_uppercase
import uhuruphotos_android.foundation.strings.api.generated.resources.passwords_must_match
import uhuruphotos_android.foundation.strings.api.generated.resources.show_password

@Composable
internal fun SettingsProfilePassword(
    state: SettingsState,
    action: (SettingsAction) -> Unit,
) {
    val profile = state.profileState
    var newPassword by remember(profile.passwordResetCounter) { mutableStateOf("") }
    var confirmPassword by remember(profile.passwordResetCounter) { mutableStateOf("") }
    var currentPassword by remember(profile.passwordResetCounter) { mutableStateOf("") }

    val policy = ProfileValidator.validatePassword(newPassword, confirmPassword)
    val editingPassword = newPassword.isNotEmpty() || confirmPassword.isNotEmpty()
    val mismatch = confirmPassword.isNotEmpty() && !policy.matchesConfirmation
    val canSubmit = policy.isValid && currentPassword.isNotEmpty() && !profile.isChangingPassword

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ProfilePasswordInput(
            label = stringResource(string.new_password),
            value = newPassword,
            isError = newPassword.isNotEmpty() && !policy.isPolicyMet,
            onValueChange = { newPassword = it },
        )
        ProfilePasswordInput(
            label = stringResource(string.confirm_new_password),
            value = confirmPassword,
            isError = mismatch,
            supportingText = if (mismatch) stringResource(string.passwords_must_match) else null,
            onValueChange = { confirmPassword = it },
        )
        PasswordPolicyHints(policy = policy, startedTyping = newPassword.isNotEmpty())
        if (editingPassword) {
            ProfilePasswordInput(
                label = stringResource(string.current_password),
                value = currentPassword,
                supportingText = stringResource(string.current_password_hint),
                onValueChange = { currentPassword = it },
            )
        }
        ProfileErrorText(profile.passwordError)
        ProfileSubmitButton(
            label = stringResource(string.change_password),
            enabled = canSubmit,
            isBusy = profile.isChangingPassword,
            onClick = { action(ChangeUserPassword(currentPassword, newPassword, confirmPassword)) },
        )
    }
}

@Composable
private fun PasswordPolicyHints(
    policy: PasswordPolicyCheck,
    startedTyping: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PolicyRuleRow(
            text = stringResource(string.password_policy_min_length),
            satisfied = policy.hasMinLength,
            showError = startedTyping && !policy.hasMinLength,
        )
        PolicyRuleRow(
            text = stringResource(string.password_policy_uppercase),
            satisfied = policy.hasUppercase,
            showError = startedTyping && !policy.hasUppercase,
        )
    }
}

@Composable
private fun PolicyRuleRow(
    text: String,
    satisfied: Boolean,
    showError: Boolean,
) {
    val color = when {
        satisfied -> MaterialTheme.colorScheme.primary
        showError -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(drawable.ic_check_circle),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

@Composable
internal fun ProfilePasswordInput(
    label: String,
    value: String,
    isError: Boolean = false,
    supportingText: String? = null,
    onValueChange: (String) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        modifier = Modifier.fillMaxWidth(),
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        supportingText = supportingText?.let { text -> { Text(text) } },
        trailingIcon = {
            UhuruActionIcon(
                onClick = { visible = !visible },
                icon = if (visible) drawable.ic_visible else drawable.ic_invisible,
                contentDescription = stringResource(
                    if (visible) string.hide_password else string.show_password
                ),
            )
        },
    )
}
