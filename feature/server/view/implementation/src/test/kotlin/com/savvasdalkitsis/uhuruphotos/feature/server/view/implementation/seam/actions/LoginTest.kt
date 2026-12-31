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
package com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.actions

import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.AuthStatusModel.AuthenticatedModel
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationLoginUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerAutoSelectorUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.seam.ServerActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.server.view.implementation.ui.ServerState
import com.savvasdalkitsis.uhuruphotos.feature.settings.domain.api.usecase.SettingsUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.usecase.FeedbackUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import usecase.ToasterUseCase

class LoginTest {

    @Test
    fun `successful login does not reselect the server after issuing tokens`() = runTest {
        val loginUseCase: AuthenticationLoginUseCase = mockk {
            coEvery { login(any(), any()) } returns Ok(AuthenticatedModel)
        }
        val serverAutoSelector: ServerAutoSelectorUseCase = mockk(relaxed = true)
        val navigator: Navigator = mockk(relaxed = true)
        val context = ServerActionsContext(
            serverUseCase = mockk<ServerUseCase>(relaxed = true),
            serverAutoSelector = serverAutoSelector,
            authenticationLoginUseCase = loginUseCase,
            settingsUseCase = mockk<SettingsUseCase>(relaxed = true),
            feedbackUseCase = mockk<FeedbackUseCase>(relaxed = true),
            navigator = navigator,
            toaster = mockk<ToasterUseCase>(relaxed = true),
        )

        with(Login(rememberCredentials = true)) {
            context.handle(
                ServerState(allowLogin = true, username = "alice", password = "secret"),
            ).toList()
        }

        coVerify(exactly = 0) { serverAutoSelector.reselect(any()) }
        verify { navigator.navigateUp() }
    }
}
