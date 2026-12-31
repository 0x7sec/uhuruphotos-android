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

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.User as DbUser
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.ChangeUserPassword
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.LoadProfileSettings
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SaveProfileDetails
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SettingsAction
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.UploadProfilePicture
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.ProfileSettingsState
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.SettingsState
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.model.User
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.usecase.UserUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import usecase.ToasterUseCase

class SettingsProfileActionsTest {

    private val userUseCase: UserUseCase = mockk(relaxed = true)
    private val avatarCompressor: AvatarImageCompressor = mockk(relaxed = true)
    private val toaster: ToasterUseCase = mockk(relaxed = true)
    private val context = SettingsActionsContext(
        settingsUseCase = mockk(relaxed = true),
        settingsUIUseCase = mockk(relaxed = true),
        avatarUseCase = mockk(relaxed = true),
        cacheUseCase = mockk(relaxed = true),
        feedbackUseCase = mockk(relaxed = true),
        searchUseCase = mockk(relaxed = true),
        biometricsUseCase = mockk(relaxed = true),
        systemUseCase = mockk(relaxed = true),
        jobsUseCase = mockk(relaxed = true),
        toaster = toaster,
        navigator = mockk(relaxed = true),
        welcomeUseCase = mockk(relaxed = true),
        uploadUseCase = mockk(relaxed = true),
        uploadsUseCase = mockk(relaxed = true),
        localMediaUseCase = mockk(relaxed = true),
        localMediaWorkScheduler = mockk(relaxed = true),
        serverUseCase = mockk(relaxed = true),
        serverAutoSelector = mockk(relaxed = true),
        authenticationLoginUseCase = mockk(relaxed = true),
        userUseCase = userUseCase,
        avatarImageCompressor = avatarCompressor,
    )

    private val sampleUser = DbUser(
        id = 4, username = "mukhlasg7", email = "old@example.com", avatar = null,
        firstName = "Mukhlas", lastName = "Ghafoor", favoriteMinRating = 4,
        scanDirectory = null, confidence = 0.5f, transcodeVideos = false,
        semanticSearchTopK = 100, publicPhotoCount = 0, dateJoined = null,
        photoCount = 1, nextcloudServerAddress = null, nextcloudUsername = null,
        nextcloudScanDirectory = null, avatarUrl = null, imageScale = 1,
        saveMetadataToDisk = "OFF", datetimeRules = "[]", defaultTimezone = "UTC",
    )

    private suspend fun reduce(initial: SettingsState, action: SettingsAction): SettingsState =
        with(action) { context.handle(initial) }.toList().fold(initial) { acc, m -> m.reduce(acc) }

    @Test
    fun `LoadProfileSettings populates profile fields from remote user`() = runTest {
        every { userUseCase.observeUser() } returns flowOf(User.RemoteUser(sampleUser))

        val state = reduce(SettingsState(), LoadProfileSettings)

        assertEquals("mukhlasg7", state.profileState.username)
        assertEquals("Mukhlas", state.profileState.firstName)
        assertEquals("Ghafoor", state.profileState.lastName)
        assertEquals("old@example.com", state.profileState.email)
    }

    @Test
    fun `SaveProfileDetails updates name without password and requires current password for email change`() = runTest {
        val base = SettingsState(
            profileState = ProfileSettingsState(
                username = "mukhlasg7", firstName = "Mukhlas", lastName = "Ghafoor", email = "old@example.com"
            )
        )
        coEvery { userUseCase.updateProfile("Ali", "Khan", null, null) } returns Ok(sampleUser)

        val nameUpdated = reduce(base, SaveProfileDetails(" Ali ", " Khan ", "old@example.com", ""))
        assertFalse(nameUpdated.profileState.isSavingProfile)
        assertNull(nameUpdated.profileState.profileError)
        coVerify { userUseCase.updateProfile("Ali", "Khan", null, null) }

        val badEmail = reduce(base, SaveProfileDetails("Ali", "Khan", "invalid", "Pass1234"))
        assertNotNull(badEmail.profileState.profileError)

        val missingPass = reduce(base, SaveProfileDetails("Ali", "Khan", "new@example.com", ""))
        assertNotNull(missingPass.profileState.profileError)

        coEvery { userUseCase.updateProfile("Ali", "Khan", "new@example.com", "OldPass1") } returns Err(
            IllegalStateException("Current password is incorrect.")
        )
        val failedEmail = reduce(base, SaveProfileDetails("Ali", "Khan", "new@example.com", "OldPass1"))
        assertEquals("Current password is incorrect.", failedEmail.profileState.profileError)
    }

    @Test
    fun `ChangeUserPassword validates policy and resets fields on success`() = runTest {
        val base = SettingsState()
        assertNotNull(reduce(base, ChangeUserPassword("OldPass1", "shortA", "shortA")).profileState.passwordError)
        assertNotNull(reduce(base, ChangeUserPassword("OldPass1", "lowercase1", "lowercase1")).profileState.passwordError)
        assertNotNull(reduce(base, ChangeUserPassword("OldPass1", "ValidPass1", "Mismatch1")).profileState.passwordError)
        assertNotNull(reduce(base, ChangeUserPassword("", "ValidPass1", "ValidPass1")).profileState.passwordError)

        coEvery { userUseCase.changePassword("OldPass1", "ValidPass1") } returns Ok(Unit)
        val changed = reduce(base, ChangeUserPassword("OldPass1", "ValidPass1", "ValidPass1"))
        assertEquals(1, changed.profileState.passwordResetCounter)
        assertNull(changed.profileState.passwordError)
        verify { toaster.show(any()) }

        coEvery { userUseCase.changePassword("Wrong", "ValidPass1") } returns Err(IllegalStateException("Wrong password"))
        val failed = reduce(base, ChangeUserPassword("Wrong", "ValidPass1", "ValidPass1"))
        assertEquals("Wrong password", failed.profileState.passwordError)
    }

    @Test
    fun `UploadProfilePicture compresses and uploads avatar and surfaces errors`() = runTest {
        val bytes = ByteArray(512) { 1 }
        coEvery { avatarCompressor.compress("content://pic") } returns Ok(bytes)
        coEvery { userUseCase.uploadAvatar(bytes, "image/jpeg") } returns Ok(sampleUser)

        val uploaded = reduce(SettingsState(), UploadProfilePicture("content://pic"))
        assertFalse(uploaded.profileState.isUploadingAvatar)
        assertNull(uploaded.profileState.profileError)
        coVerify { userUseCase.uploadAvatar(bytes, "image/jpeg") }

        coEvery { avatarCompressor.compress("content://bad") } returns Err(IllegalStateException("Unreadable"))
        val failed = reduce(SettingsState(), UploadProfilePicture("content://bad"))
        assertEquals("Unreadable", failed.profileState.profileError)
    }
}
