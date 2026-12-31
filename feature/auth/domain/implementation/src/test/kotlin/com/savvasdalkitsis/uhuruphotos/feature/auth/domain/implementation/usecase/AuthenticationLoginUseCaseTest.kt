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

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.cookies.WebCookies
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.repository.AuthenticationRepository
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.service.http.AuthenticationService
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.Database
import com.savvasdalkitsis.uhuruphotos.foundation.image.api.usecase.ImageCacheUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.Preferences
import com.savvasdalkitsis.uhuruphotos.foundation.video.api.usecase.VideoCacheUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.worker.api.usecase.WorkScheduleUseCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.Test

class AuthenticationLoginUseCaseTest {

    private val authenticationRepository = mockk<AuthenticationRepository>(relaxed = true)
    private val database = mockk<Database>(relaxed = true)
    private val imageCache = mockk<ImageCacheUseCase>(relaxed = true)
    private val videoCache = mockk<VideoCacheUseCase>(relaxed = true)
    private val workScheduler = mockk<WorkScheduleUseCase>(relaxed = true)
    private val webCookies = mockk<WebCookies>(relaxed = true)
    private val preferences = mockk<Preferences>(relaxed = true)
    private val useCase = AuthenticationLoginUseCase(
        authenticationService = mockk<AuthenticationService>(relaxed = true),
        authenticationRepository = authenticationRepository,
        db = database,
        imageCacheUseCase = imageCache,
        videoCacheUseCase = videoCache,
        workScheduleUseCase = workScheduler,
        webCookies = webCookies,
        preferences = preferences,
    )

    @Test
    fun `logout clears credentials and all user-linked data`() = runBlocking {
        every { authenticationRepository.getUsername() } returns "alice"
        every { authenticationRepository.getPassword() } returns "secret"

        useCase.logOut()

        verify { workScheduler.cancelAllScheduledWork() }
        verify { database.transaction(any(), any()) }
        verify { imageCache.clearAll() }
        verify { videoCache.clearAll() }
        verify { authenticationRepository.clearUsername() }
        verify { authenticationRepository.clearPassword() }
        verify { authenticationRepository.clearUserId() }
        verify { webCookies.clearAll() }
        verify { preferences.remove("recentSearches") }
        verify { preferences.remove("searchSuggestions") }
        verify { preferences.remove("lastFeedRefresh") }
    }
}
