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
package com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.validation

data class PasswordPolicyCheck(
    val hasMinLength: Boolean,
    val hasUppercase: Boolean,
    val matchesConfirmation: Boolean,
) {
    val isPolicyMet: Boolean get() = hasMinLength && hasUppercase
    val isValid: Boolean get() = isPolicyMet && matchesConfirmation
}

object ProfileValidator {
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_AVATAR_BYTES = 200 * 1024

    private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun validatePassword(password: String, confirmPassword: String): PasswordPolicyCheck =
        PasswordPolicyCheck(
            hasMinLength = password.length >= MIN_PASSWORD_LENGTH,
            hasUppercase = password.any { it.isUpperCase() },
            matchesConfirmation = password.isNotEmpty() && password == confirmPassword,
        )

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.isEmpty() || EMAIL_REGEX.matches(trimmed)
    }
}
