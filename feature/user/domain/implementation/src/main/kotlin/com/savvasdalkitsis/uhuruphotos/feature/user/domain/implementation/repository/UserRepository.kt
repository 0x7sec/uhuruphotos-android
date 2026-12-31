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
package com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.map
import com.github.michaelbull.result.mapError
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationLoginUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.Credentials
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.extensions.awaitSingleOrNull
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.User
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.UserQueries
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.validation.ProfileValidator
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.service.http.UserService
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.service.http.request.UpdateUserRequestData
import com.savvasdalkitsis.uhuruphotos.foundation.coroutines.api.async
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.andThenTry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject

internal class UserRepository @Inject constructor(
    private val userService: UserService,
    private val userQueries: UserQueries,
    private val authenticationUseCase: AuthenticationUseCase,
    private val authenticationLoginUseCase: AuthenticationLoginUseCase,
    private val userErrorParser: UserErrorParser,
) {

    fun observeUser(): Flow<User?> = userQueries.getUser()
        .asFlow().mapToOneOrNull(Dispatchers.IO).distinctUntilChanged()

    suspend fun getUser(): User? = userQueries.getUser().awaitSingleOrNull()

    suspend fun refreshUser(): Result<User, Throwable> = authenticationUseCase.getUserIdFromToken()
        .andThenTry { id ->
            userService.getUser(id)
        }.map { userResult ->
            val user = userResult.toUser()
            async { userQueries.addUser(user) }
            user
        }

    suspend fun updateProfile(
        firstName: String,
        lastName: String,
        email: String?,
        currentPassword: String?,
    ): Result<User, Throwable> {
        if (email != null && !ProfileValidator.isValidEmail(email)) {
            return Err(IllegalArgumentException("Enter a valid email address"))
        }
        val request = UpdateUserRequestData(
            firstName = firstName,
            lastName = lastName,
            email = email,
            currentPassword = currentPassword?.takeIf { it.isNotEmpty() },
        )
        return authenticationUseCase.getUserIdFromToken()
            .andThenTry { id -> userService.updateUser(id, request) }
            .mapError(userErrorParser::normalizeError)
            .map { response -> persistUser(response.toUser()) }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit, Throwable> {
        if (!ProfileValidator.validatePassword(newPassword, newPassword).isPolicyMet) {
            return Err(IllegalArgumentException("Password must be at least 8 characters with 1 capital letter"))
        }
        if (currentPassword.isEmpty()) {
            return Err(IllegalArgumentException("Current password is required"))
        }
        val request = UpdateUserRequestData(
            password = newPassword,
            currentPassword = currentPassword,
        )
        return authenticationUseCase.getUserIdFromToken()
            .andThenTry { id -> userService.updateUser(id, request) }
            .mapError(userErrorParser::normalizeError)
            .andThen { response ->
                val user = persistUser(response.toUser())
                refreshSessionAfterPasswordChange(user.username, newPassword)
                Ok(Unit)
            }
    }

    suspend fun uploadAvatar(
        imageBytes: ByteArray,
        mimeType: String,
    ): Result<User, Throwable> {
        if (imageBytes.isEmpty() || imageBytes.size > ProfileValidator.MAX_AVATAR_BYTES) {
            return Err(IllegalArgumentException("Maximum file size allowed is 200 kB"))
        }
        val extension = if (mimeType.contains("png", ignoreCase = true)) "png" else "jpg"
        val part = MultipartBody.Part.createFormData(
            name = "avatar",
            filename = "avatar_${System.currentTimeMillis()}.$extension",
            body = imageBytes.toRequestBody(mimeType.toMediaType()),
        )
        return authenticationUseCase.getUserIdFromToken()
            .andThenTry { id -> userService.uploadAvatar(id, part) }
            .mapError(userErrorParser::normalizeError)
            .map { response -> persistUser(response.toUser()) }
    }

    private suspend fun persistUser(user: User): User {
        async { userQueries.addUser(user) }
        return user
    }

    private suspend fun refreshSessionAfterPasswordChange(
        username: String,
        newPassword: String,
    ): Result<Unit, Throwable> {
        val saved = authenticationLoginUseCase.loadSavedCredentials()
        val loginUsername = username.ifBlank { saved?.username.orEmpty() }
        if (loginUsername.isBlank()) return Ok(Unit)
        val credentials = Credentials(loginUsername, newPassword)
        if (saved != null) {
            authenticationLoginUseCase.saveCredentials(credentials)
        }
        return authenticationLoginUseCase.login(
            credentials = credentials,
            rememberCredentials = saved != null,
        ).map { Unit }
    }
}