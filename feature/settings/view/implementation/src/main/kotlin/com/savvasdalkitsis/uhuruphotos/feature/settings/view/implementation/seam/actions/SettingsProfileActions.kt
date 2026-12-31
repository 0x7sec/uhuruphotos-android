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
package com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions

import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.onFailure
import com.github.michaelbull.result.onSuccess
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.DisplayProfile
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.SetChangingPassword
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.SetSavingProfile
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.SetUploadingAvatar
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.SettingsActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.SettingsMutation
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.SettingsState
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.model.User
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.validation.ProfileValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.avatar_update_failed
import uhuruphotos_android.foundation.strings.api.generated.resources.avatar_updated
import uhuruphotos_android.foundation.strings.api.generated.resources.password_update_failed
import uhuruphotos_android.foundation.strings.api.generated.resources.password_updated
import uhuruphotos_android.foundation.strings.api.generated.resources.profile_update_failed
import uhuruphotos_android.foundation.strings.api.generated.resources.profile_updated

data object LoadProfileSettings : SettingsAction() {
    override fun SettingsActionsContext.handle(state: SettingsState): Flow<SettingsMutation> =
        userUseCase.observeUser()
            .filterIsInstance<User.RemoteUser>()
            .map { user ->
                val model = user.model
                DisplayProfile(
                    username = model.username,
                    firstName = model.firstName.orEmpty(),
                    lastName = model.lastName.orEmpty(),
                    email = model.email,
                )
            }
}

data class SaveProfileDetails(
    val firstName: String,
    val lastName: String,
    val email: String,
    val currentPassword: String,
) : SettingsAction() {
    override fun SettingsActionsContext.handle(state: SettingsState): Flow<SettingsMutation> = flow {
        val cleanFirst = firstName.trim()
        val cleanLast = lastName.trim()
        val cleanEmail = email.trim()
        val emailChanged = cleanEmail != state.profileState.email.trim()
        if (!ProfileValidator.isValidEmail(cleanEmail)) {
            emit(SetSavingProfile(saving = false, error = "Enter a valid email address"))
            return@flow
        }
        if (emailChanged && currentPassword.isEmpty()) {
            emit(SetSavingProfile(saving = false, error = "Current password is required to change email"))
            return@flow
        }
        emit(SetSavingProfile(saving = true, error = null))
        userUseCase.updateProfile(
            firstName = cleanFirst,
            lastName = cleanLast,
            email = if (emailChanged) cleanEmail else null,
            currentPassword = if (emailChanged) currentPassword else null,
        ).onSuccess {
            emit(SetSavingProfile(saving = false, error = null))
            toaster.show(string.profile_updated)
        }.onFailure { error ->
            emit(SetSavingProfile(saving = false, error = error.message))
            toaster.show(string.profile_update_failed)
        }
    }
}

data class ChangeUserPassword(
    val currentPassword: String,
    val newPassword: String,
    val confirmPassword: String,
) : SettingsAction() {
    override fun SettingsActionsContext.handle(state: SettingsState): Flow<SettingsMutation> = flow {
        val check = ProfileValidator.validatePassword(newPassword, confirmPassword)
        val validationError = when {
            !check.isPolicyMet -> "Password must be at least 8 characters with 1 capital letter"
            !check.matchesConfirmation -> "Passwords must match"
            currentPassword.isEmpty() -> "Current password is required"
            else -> null
        }
        if (validationError != null) {
            emit(SetChangingPassword(changing = false, error = validationError))
            return@flow
        }
        emit(SetChangingPassword(changing = true, error = null))
        userUseCase.changePassword(currentPassword, newPassword)
            .onSuccess {
                emit(SetChangingPassword(changing = false, error = null, resetFields = true))
                toaster.show(string.password_updated)
            }
            .onFailure { error ->
                emit(SetChangingPassword(changing = false, error = error.message))
                toaster.show(string.password_update_failed)
            }
    }
}

data class UploadProfilePicture(
    val uriString: String,
) : SettingsAction() {
    override fun SettingsActionsContext.handle(state: SettingsState): Flow<SettingsMutation> = flow {
        emit(SetUploadingAvatar(uploading = true, error = null))
        avatarImageCompressor.compress(uriString)
            .andThen { bytes -> userUseCase.uploadAvatar(bytes, "image/jpeg") }
            .onSuccess {
                emit(SetUploadingAvatar(uploading = false, error = null))
                toaster.show(string.avatar_updated)
            }
            .onFailure { error ->
                emit(SetUploadingAvatar(uploading = false, error = error.message))
                toaster.show(string.avatar_update_failed)
            }
    }
}
