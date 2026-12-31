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
package com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.usecase

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.AuthStatusModel.AuthenticatedModel
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationLoginUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.repository.AuthenticationRepository
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.service.http.AuthenticationService
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.service.http.response.AuthenticationRefreshResponseData
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

class AuthenticationUseCaseTest {

    @Test
    fun `persists a rotated refresh token returned by refresh`() = runTest {
        val repository = mockk<AuthenticationRepository>(relaxed = true)
        val service = mockk<AuthenticationService> {
            coEvery { refreshToken(any()) } returns Response.success(
                AuthenticationRefreshResponseData(access = "new-access", refresh = "new-refresh")
            )
        }
        val useCase = AuthenticationUseCase(
            authenticationService = service,
            jwtUseCase = mockk<JwtUseCase>(relaxed = true),
            authenticationRepository = repository,
            authenticationLoginUseCase = mockk<AuthenticationLoginUseCase>(relaxed = true),
        )

        val result = useCase.refreshAccessToken("old-refresh")

        assertEquals(AuthenticatedModel, result)
        verify(timeout = 3_000) { repository.saveRefreshToken("new-refresh") }
    }
}
