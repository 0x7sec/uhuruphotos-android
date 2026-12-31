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
package com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state

import androidx.compose.runtime.Immutable

@Immutable
data class ProfileSettingsState(
    val username: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val isSavingProfile: Boolean = false,
    val isChangingPassword: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val passwordResetCounter: Int = 0,
    val profileError: String? = null,
    val passwordError: String? = null,
)
