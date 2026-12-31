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
package com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.repository

import app.cash.sqldelight.adapter.primitive.FloatColumnAdapter
import app.cash.sqldelight.adapter.primitive.IntColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.AuthStatusModel.AuthenticatedModel
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationLoginUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.Credentials
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.User
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.UserQueries
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.validation.ProfileValidator
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.service.http.UserService
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.service.http.request.UpdateUserRequestData
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.service.http.response.UserResponseData
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class UserRepositoryTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply {
        Database.Schema.create(this)
    }
    private val userService: UserService = mockk()
    private val userQueries = UserQueries(
        driver,
        User.Adapter(
            IntColumnAdapter,
            IntColumnAdapter,
            FloatColumnAdapter,
            IntColumnAdapter,
            IntColumnAdapter,
            IntColumnAdapter,
            IntColumnAdapter,
        ),
    )
    private val authUseCase: AuthenticationUseCase = mockk()
    private val loginUseCase: AuthenticationLoginUseCase = mockk()
    private val moshi = Moshi.Builder().build()
    private val repository = UserRepository(
        userService = userService,
        userQueries = userQueries,
        authenticationUseCase = authUseCase,
        authenticationLoginUseCase = loginUseCase,
        userErrorParser = UserErrorParser(moshi),
    )

    @After
    fun tearDown() {
        driver.close()
    }

    private fun sampleResponse(
        firstName: String = "Mukhlas",
        lastName: String = "Ghafoor",
        email: String = "user@example.com",
        avatarUrl: String? = "/media/avatars/avatar_1.jpg",
    ) = UserResponseData(
        id = 4,
        username = "mukhlasg7",
        email = email,
        scanDirectory = "/photos",
        confidence = 0.5f,
        transcodeVideos = false,
        semanticSearchTopK = 100,
        firstName = firstName,
        lastName = lastName,
        publicPhotoCount = 0,
        dateJoined = "2026-01-01",
        avatar = avatarUrl,
        photoCount = 10,
        nextcloudServerAddress = null,
        nextcloudUsername = null,
        nextcloudScanDirectory = null,
        avatarUrl = avatarUrl,
        favoriteMinRating = 4,
        imageScale = 1f,
        saveMetadataToDisk = "OFF",
        datetimeRules = "[]",
        defaultTimezone = "UTC",
    )

    @Test
    fun `password policy enforces 8 characters, uppercase letter, and matching confirmation`() {
        assertFalse(ProfileValidator.validatePassword("Short1A", "Short1A").isPolicyMet)
        assertFalse(ProfileValidator.validatePassword("lowercase123", "lowercase123").isPolicyMet)
        assertTrue(ProfileValidator.validatePassword("Validpass", "Validpass").isValid)
        assertFalse(ProfileValidator.validatePassword("Validpass", "Different").isValid)
        assertTrue(ProfileValidator.isValidEmail(""))
        assertTrue(ProfileValidator.isValidEmail("mukhlas@example.com"))
        assertFalse(ProfileValidator.isValidEmail("not-an-email"))
    }

    @Test
    fun `updateProfile patches user and persists updated fields`() = runTest {
        coEvery { authUseCase.getUserIdFromToken() } returns Ok("4")
        val requestSlot = slot<UpdateUserRequestData>()
        coEvery { userService.updateUser("4", capture(requestSlot)) } returns sampleResponse(
            firstName = "Ali",
            lastName = "Khan",
            email = "ali@example.com",
        )

        val result = repository.updateProfile("Ali", "Khan", "ali@example.com", "OldPass1")

        assertTrue(result.isOk)
        assertEquals("Ali", requestSlot.captured.firstName)
        assertEquals("Khan", requestSlot.captured.lastName)
        assertEquals("ali@example.com", requestSlot.captured.email)
        assertEquals("OldPass1", requestSlot.captured.currentPassword)
        assertNull(requestSlot.captured.password)
        val stored = userQueries.getUser().executeAsOne()
        assertEquals("Ali", stored.firstName)
        assertEquals("ali@example.com", stored.email)
    }

    @Test
    fun `updateProfile rejects invalid email before calling server`() = runTest {
        val result = repository.updateProfile("Ali", "Khan", "bad-email", null)

        assertTrue(result.isErr)
        coVerify(exactly = 0) { userService.updateUser(any(), any()) }
    }

    @Test
    fun `changePassword enforces policy, updates password, and refreshes session without logout`() = runTest {
        assertTrue(repository.changePassword("OldPass1", "shortA1").isErr)
        assertTrue(repository.changePassword("OldPass1", "alllowercase").isErr)
        assertTrue(repository.changePassword("", "ValidPass1").isErr)

        coEvery { authUseCase.getUserIdFromToken() } returns Ok("4")
        coEvery { userService.updateUser("4", any()) } returns sampleResponse()
        coEvery { loginUseCase.loadSavedCredentials() } returns Credentials("mukhlasg7", "OldPass1")
        coEvery { loginUseCase.saveCredentials(any()) } returns Unit
        coEvery { loginUseCase.login(Credentials("mukhlasg7", "NewPass1"), true) } returns Ok(AuthenticatedModel)

        val result = repository.changePassword("OldPass1", "NewPass1")

        assertTrue(result.isOk)
        coVerify { loginUseCase.saveCredentials(Credentials("mukhlasg7", "NewPass1")) }
        coVerify {
            userService.updateUser(
                "4",
                UpdateUserRequestData(password = "NewPass1", currentPassword = "OldPass1"),
            )
        }
        coVerify { loginUseCase.login(Credentials("mukhlasg7", "NewPass1"), true) }
        coVerify(exactly = 0) { loginUseCase.logOut() }
    }

    @Test
    fun `changePassword succeeds when server saved the new password but session refresh fails`() = runTest {
        coEvery { authUseCase.getUserIdFromToken() } returns Ok("4")
        coEvery { userService.updateUser("4", any()) } returns sampleResponse()
        coEvery { loginUseCase.loadSavedCredentials() } returns Credentials("mukhlasg7", "OldPass1")
        coEvery { loginUseCase.saveCredentials(any()) } returns Unit
        coEvery { loginUseCase.login(any(), any()) } returns com.github.michaelbull.result.Err(
            java.io.IOException("offline"),
        )

        val result = repository.changePassword("OldPass1", "NewPass1")

        assertTrue(result.isOk)
        coVerify { loginUseCase.saveCredentials(Credentials("mukhlasg7", "NewPass1")) }
    }

    @Test
    fun `changePassword surfaces Django error message when current password is wrong`() = runTest {
        val errorBody = """{"current_password":["Current password is incorrect."]}"""
            .toResponseBody("application/json".toMediaType())
        val httpError = HttpException(Response.error<UserResponseData>(400, errorBody))
        coEvery { authUseCase.getUserIdFromToken() } returns Ok("4")
        coEvery { userService.updateUser("4", any()) } throws httpError

        val result = repository.changePassword("WrongPass", "NewPass1")

        assertTrue(result.isErr)
        assertEquals("Current password is incorrect.", result.error.message)
        coVerify(exactly = 0) { loginUseCase.login(any(), any()) }
    }

    @Test
    fun `uploadAvatar rejects oversized images and uploads valid multipart avatar`() = runTest {
        val tooLarge = ByteArray(ProfileValidator.MAX_AVATAR_BYTES + 1) { 1 }
        assertTrue(repository.uploadAvatar(tooLarge, "image/jpeg").isErr)

        coEvery { authUseCase.getUserIdFromToken() } returns Ok("4")
        val partSlot = slot<MultipartBody.Part>()
        coEvery { userService.uploadAvatar("4", capture(partSlot)) } returns sampleResponse(
            avatarUrl = "/media/avatars/new.jpg",
        )

        val result = repository.uploadAvatar(ByteArray(1024) { 2 }, "image/jpeg")

        assertTrue(result.isOk)
        assertEquals("/media/avatars/new.jpg", result.value.avatarUrl)
        assertTrue(partSlot.captured.headers.toString().contains("name=\"avatar\""))
        assertEquals("/media/avatars/new.jpg", userQueries.getUser().executeAsOne().avatar)
    }
}
