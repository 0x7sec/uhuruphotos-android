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

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions.SavePublicServerUrl
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.SettingsState
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SavePublicServerUrlTest {

    @Test
    fun `saving a public server url activates it`() = runTest {
        val serverUseCase: ServerUseCase = mockk(relaxed = true)
        val context = createContext(serverUseCase)

        with(SavePublicServerUrl("https://new.example.com")) {
            context.handle(SettingsState()).toList()
        }

        coVerify { serverUseCase.setPublicServerUrl("https://new.example.com") }
        coVerify { serverUseCase.revertToPublicServerUrl() }
    }

    @Test
    fun `saving a public server url preserves active local server connection`() = runTest {
        val serverUseCase: ServerUseCase = mockk(relaxed = true) {
            every { getLocalServerUrl() } returns "http://192.168.1.50:8000"
            every { getActiveServerUrl() } returns "http://192.168.1.50:8000"
        }
        val context = createContext(serverUseCase)

        with(SavePublicServerUrl("https://new.example.com")) {
            context.handle(SettingsState()).toList()
        }

        coVerify { serverUseCase.setPublicServerUrl("https://new.example.com") }
        coVerify(exactly = 0) { serverUseCase.revertToPublicServerUrl() }
    }

    private fun createContext(serverUseCase: ServerUseCase) = SettingsActionsContext(
        settingsUseCase = mockk(relaxed = true),
        settingsUIUseCase = mockk(relaxed = true),
        avatarUseCase = mockk(relaxed = true),
        cacheUseCase = mockk(relaxed = true),
        feedbackUseCase = mockk(relaxed = true),
        searchUseCase = mockk(relaxed = true),
        biometricsUseCase = mockk(relaxed = true),
        systemUseCase = mockk(relaxed = true),
        jobsUseCase = mockk(relaxed = true),
        toaster = mockk(relaxed = true),
        navigator = mockk(relaxed = true),
        welcomeUseCase = mockk(relaxed = true),
        uploadUseCase = mockk(relaxed = true),
        uploadsUseCase = mockk(relaxed = true),
        localMediaUseCase = mockk(relaxed = true),
        localMediaWorkScheduler = mockk(relaxed = true),
        serverUseCase = serverUseCase,
        serverAutoSelector = mockk(relaxed = true),
        authenticationLoginUseCase = mockk(relaxed = true),
        userUseCase = mockk(relaxed = true),
        avatarImageCompressor = mockk(relaxed = true),
    )
}
