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
package com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.usecase

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.ServerTokenModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalPermissions
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.site.domain.api.model.SiteOptionsModel
import com.savvasdalkitsis.uhuruphotos.feature.site.domain.api.usecase.SiteUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.work.UploadWorkScheduler
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.usecase.UserUseCase
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.model.WelcomeStatus
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.WelcomeUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.repository.UploadRepository
import com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.service.http.UploadService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class UploadUseCaseTest {

    @Test
    fun `rechecks upload capability when authentication becomes available`() = runTest {
        val status = MutableStateFlow(
            WelcomeStatus(LocalPermissions.Granted, ServerTokenModel.NotFoundModel)
        )
        val welcomeUseCase = mockk<WelcomeUseCase> {
            every { observeWelcomeStatus() } returns status
            coEvery { getWelcomeStatus() } answers { status.value }
        }
        val siteUseCase = mockk<SiteUseCase> {
            coEvery { getSiteOptions() } returns Result.success(SiteOptionsModel(allowUpload = true))
        }
        val useCase = UploadUseCase(
            siteUseCase = siteUseCase,
            userUseCase = mockk<UserUseCase>(relaxed = true),
            uploadRepository = mockk<UploadRepository>(relaxed = true),
            uploadService = mockk<UploadService>(relaxed = true),
            localMediaUseCase = mockk<LocalMediaUseCase>(relaxed = true),
            remoteMediaUseCase = mockk<RemoteMediaUseCase>(relaxed = true),
            uploadWorkScheduler = mockk<UploadWorkScheduler>(relaxed = true),
            chunkedUploader = mockk(relaxed = true),
            welcomeUseCase = welcomeUseCase,
        )
        val emissions = mutableListOf<UploadCapability>()
        val collector = launch {
            useCase.observeSingleCanUpload().collect(emissions::add)
        }
        runCurrent()

        assertEquals(listOf(UploadCapability.NotSetUpWithAServer), emissions)

        status.value = WelcomeStatus(LocalPermissions.Granted, ServerTokenModel.ValidModel("token"))
        runCurrent()

        assertEquals(listOf(UploadCapability.NotSetUpWithAServer, UploadCapability.CanUpload), emissions)
        collector.cancel()
    }

    @Test
    fun `retries upload capability after an offline check`() = runTest {
        val status = MutableStateFlow(
            WelcomeStatus(LocalPermissions.Granted, ServerTokenModel.ValidModel("token"))
        )
        val welcomeUseCase = mockk<WelcomeUseCase> {
            every { observeWelcomeStatus() } returns status
            coEvery { getWelcomeStatus() } answers { status.value }
        }
        val siteUseCase = mockk<SiteUseCase> {
            coEvery { getSiteOptions() } returnsMany listOf(
                Result.failure(IOException("offline")),
                Result.success(SiteOptionsModel(allowUpload = true)),
            )
        }
        val useCase = UploadUseCase(
            siteUseCase = siteUseCase,
            userUseCase = mockk<UserUseCase>(relaxed = true),
            uploadRepository = mockk<UploadRepository>(relaxed = true),
            uploadService = mockk<UploadService>(relaxed = true),
            localMediaUseCase = mockk<LocalMediaUseCase>(relaxed = true),
            remoteMediaUseCase = mockk<RemoteMediaUseCase>(relaxed = true),
            uploadWorkScheduler = mockk<UploadWorkScheduler>(relaxed = true),
            chunkedUploader = mockk(relaxed = true),
            welcomeUseCase = welcomeUseCase,
        )

        val capabilities = useCase.observeSingleCanUpload().take(2).toList()

        assertEquals(listOf(UploadCapability.UnableToCheck, UploadCapability.CanUpload), capabilities)
    }
}
