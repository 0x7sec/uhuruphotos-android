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
package com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam

data class DisplayProfile(
    val username: String,
    val firstName: String,
    val lastName: String,
    val email: String,
) : SettingsMutation({
    it.copy(
        profileState = it.profileState.copy(
            username = username,
            firstName = firstName,
            lastName = lastName,
            email = email,
        )
    )
})

data class SetSavingProfile(
    val saving: Boolean,
    val error: String? = null,
) : SettingsMutation({
    it.copy(
        profileState = it.profileState.copy(
            isSavingProfile = saving,
            profileError = error,
        )
    )
})

data class SetChangingPassword(
    val changing: Boolean,
    val error: String? = null,
    val resetFields: Boolean = false,
) : SettingsMutation({
    it.copy(
        profileState = it.profileState.copy(
            isChangingPassword = changing,
            passwordError = error,
            passwordResetCounter = if (resetFields) it.profileState.passwordResetCounter + 1 else it.profileState.passwordResetCounter,
        )
    )
})

data class SetUploadingAvatar(
    val uploading: Boolean,
    val error: String? = null,
) : SettingsMutation({
    it.copy(
        profileState = it.profileState.copy(
            isUploadingAvatar = uploading,
            profileError = error,
        )
    )
})
