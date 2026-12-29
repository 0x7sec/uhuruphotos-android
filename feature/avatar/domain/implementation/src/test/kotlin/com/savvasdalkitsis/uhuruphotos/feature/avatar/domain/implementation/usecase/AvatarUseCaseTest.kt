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
package com.savvasdalkitsis.uhuruphotos.feature.avatar.domain.implementation.usecase

import app.cash.turbine.test
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.ServerTokenModel
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.ServerKindState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.SyncState
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.model.JobModel
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.model.JobStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.model.JobsStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.usecase.JobsUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalPermissions
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.model.RemoteUserModel
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.model.User
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.usecase.UserUseCase
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.model.WelcomeStatus
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.WelcomeUseCase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarUseCaseTest {

    private val welcomeStatus = MutableStateFlow(
        WelcomeStatus(LocalPermissions.Granted, ServerTokenModel.ValidModel("token"))
    )
    private val activeServerUrl = MutableStateFlow("https://photos.example.com")
    private val localServerUrl = MutableStateFlow<String?>(null)
    private val jobsStatus = MutableStateFlow(JobsStatusModel(emptyMap()))
    private val userFlow = MutableStateFlow<User>(User.RemoteUser(remoteUserModel()))

    private val userUseCase: UserUseCase = mockk {
        every { observeUser() } returns userFlow
    }
    private val serverUseCase: ServerUseCase = mockk {
        every { observeServerUrl() } returns activeServerUrl
        every { observeLocalServerUrl() } returns localServerUrl
    }
    private val jobsUseCase: JobsUseCase = mockk {
        every { observeJobsStatusFilteredBySettings() } returns jobsStatus
    }
    private val welcomeUseCase: WelcomeUseCase = mockk {
        every { observeWelcomeStatus() } returns welcomeStatus
    }

    private val underTest = AvatarUseCase(
        userUseCase = userUseCase,
        serverUseCase = serverUseCase,
        jobsUseCase = jobsUseCase,
        welcomeUseCase = welcomeUseCase,
    )

    private fun remoteUserModel(
        firstName: String? = "Ada",
        lastName: String? = "Lovelace",
        avatar: String? = "/media/avatar.png",
    ): RemoteUserModel = mockk {
        every { id } returns 1
        every { this@mockk.firstName } returns firstName
        every { this@mockk.lastName } returns lastName
        every { this@mockk.avatar } returns avatar
    }

    @Test
    fun `reports local server kind when active url matches local server url`() = runTest {
        localServerUrl.value = "http://192.168.1.5:8000"
        activeServerUrl.value = "http://192.168.1.5:8000"

        val state = underTest.getAvatarState().first()

        assertEquals(ServerKindState.LOCAL, state.serverKind)
        assertEquals("http://192.168.1.5:8000/media/avatar.png", state.avatarUrl)
        assertEquals("AL", state.initials)
        assertEquals("Ada Lovelace", state.userFullName)
        assertEquals(SyncState.GOOD, state.syncState)
    }

    @Test
    fun `reports public server kind when active url differs from local server url`() = runTest {
        localServerUrl.value = "http://192.168.1.5:8000"
        activeServerUrl.value = "https://photos.example.com"

        assertEquals(ServerKindState.PUBLIC, underTest.getAvatarState().first().serverKind)
    }

    @Test
    fun `reports public server kind when no local server url is configured`() = runTest {
        localServerUrl.value = null
        activeServerUrl.value = "https://photos.example.com"

        assertEquals(ServerKindState.PUBLIC, underTest.getAvatarState().first().serverKind)
    }

    @Test
    fun `reports public server kind when active and local urls are both blank`() = runTest {
        localServerUrl.value = ""
        activeServerUrl.value = ""

        assertEquals(ServerKindState.PUBLIC, underTest.getAvatarState().first().serverKind)
    }

    @Test
    fun `updates server kind when active server switches between local and public`() = runTest {
        localServerUrl.value = "http://192.168.1.5:8000"
        activeServerUrl.value = "https://photos.example.com"

        underTest.getAvatarState().test {
            assertEquals(ServerKindState.PUBLIC, awaitItem().serverKind)

            activeServerUrl.value = "http://192.168.1.5:8000"
            assertEquals(ServerKindState.LOCAL, awaitItem().serverKind)

            activeServerUrl.value = "https://photos.example.com"
            assertEquals(ServerKindState.PUBLIC, awaitItem().serverKind)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `maps job status to sync state without remote access`() = runTest {
        welcomeStatus.value = WelcomeStatus(LocalPermissions.Granted, ServerTokenModel.NotFoundModel)
        jobsStatus.value = JobsStatusModel(mapOf(JobModel.FULL_FEED_SYNC to JobStatusModel.FailedModel))

        assertEquals(AvatarState(syncState = SyncState.BAD), underTest.getAvatarState().first())

        jobsStatus.value = JobsStatusModel(mapOf(JobModel.FULL_FEED_SYNC to JobStatusModel.InProgressModel(50)))

        assertEquals(AvatarState(syncState = SyncState.IN_PROGRESS), underTest.getAvatarState().first())
    }
}
