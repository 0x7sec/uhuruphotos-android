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
package com.savvasdalkitsis.uhuruphotos.feature.feed.view.implementation.seam.actions

import app.cash.turbine.test
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.ServerTokenModel
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.implementation.seam.FeedActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.implementation.seam.FeedMutation.HideRequestForCloudSync
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.implementation.seam.FeedMutation.ShowRequestForCloudSync
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalPermissions
import com.savvasdalkitsis.uhuruphotos.feature.settings.domain.api.usecase.SettingsUIUseCase
import com.savvasdalkitsis.uhuruphotos.feature.sync.domain.api.model.SyncStatus
import com.savvasdalkitsis.uhuruphotos.feature.sync.domain.api.usecase.SyncUseCase
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.model.WelcomeStatus
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.WelcomeUseCase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudSyncHeaderTest {

    private val welcomeStatus = MutableStateFlow(
        WelcomeStatus(
            permissions = LocalPermissions.Granted,
            refreshToken = ServerTokenModel.ValidModel("token"),
        )
    )
    private val syncEnabled = MutableStateFlow(false)
    private val syncStatus = MutableStateFlow(SyncStatus.Disabled)
    private var showBanner = true

    private val welcomeUseCase: WelcomeUseCase = mockk {
        every { observeWelcomeStatus() } returns welcomeStatus
    }
    private val syncUseCase: SyncUseCase = mockk {
        every { observeSyncEnabled() } returns syncEnabled
        every { observeSyncStatus() } returns syncStatus
    }
    private val settingsUIUseCase: SettingsUIUseCase = mockk {
        every { getShowBannerAskingForCloudSyncOnFeed() } answers { showBanner }
    }
    private val context: FeedActionsContext = mockk(relaxed = true) {
        every { welcomeUseCase } returns this@CloudSyncHeaderTest.welcomeUseCase
        every { syncUseCase } returns this@CloudSyncHeaderTest.syncUseCase
        every { settingsUIUseCase } returns this@CloudSyncHeaderTest.settingsUIUseCase
    }

    private fun headerMutations() = with(LoadFeed) { context.cloudSyncHeader() }

    @Test
    fun `does not request cloud sync when already enabled and server is unavailable`() = runTest {
        syncEnabled.value = true
        syncStatus.value = SyncStatus.NotAvailable

        assertEquals(HideRequestForCloudSync, headerMutations().first())
    }

    @Test
    fun `requests cloud sync when user has remote access and has not enabled it`() = runTest {
        syncEnabled.value = false
        syncStatus.value = SyncStatus.Disabled

        assertEquals(ShowRequestForCloudSync, headerMutations().first())
    }

    @Test
    fun `hides cloud sync request once user enables sync`() = runTest {
        syncEnabled.value = false

        headerMutations().test {
            assertEquals(ShowRequestForCloudSync, awaitItem())

            syncEnabled.value = true

            assertEquals(HideRequestForCloudSync, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `does not request cloud sync without remote access`() = runTest {
        welcomeStatus.value = WelcomeStatus(
            permissions = LocalPermissions.Granted,
            refreshToken = ServerTokenModel.NotFoundModel,
        )

        assertEquals(HideRequestForCloudSync, headerMutations().first())
    }

    @Test
    fun `does not request cloud sync when user dismissed the banner`() = runTest {
        showBanner = false

        assertEquals(HideRequestForCloudSync, headerMutations().first())
    }
}
