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

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.ServerTokenModel
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.api.usecase.FeedUseCase
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.api.worker.FeedWorkScheduler
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.implementation.seam.FeedActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.implementation.seam.FeedMutation.StartRefreshing
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.implementation.seam.FeedMutation.StopRefreshing
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.implementation.ui.state.FeedState
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalPermissions
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.worker.LocalMediaWorkScheduler
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.model.WelcomeStatus
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.WelcomeUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RefreshFeedTest {

    private val feedUseCase: FeedUseCase = mockk(relaxed = true)
    private val feedWorkScheduler: FeedWorkScheduler = mockk(relaxed = true)
    private val localMediaWorkScheduler: LocalMediaWorkScheduler = mockk(relaxed = true)
    private val welcomeUseCase: WelcomeUseCase = mockk()

    private val context: FeedActionsContext = mockk(relaxed = true) {
        every { feedUseCase } returns this@RefreshFeedTest.feedUseCase
        every { feedWorkScheduler } returns this@RefreshFeedTest.feedWorkScheduler
        every { localMediaWorkScheduler } returns this@RefreshFeedTest.localMediaWorkScheduler
        every { welcomeUseCase } returns this@RefreshFeedTest.welcomeUseCase
    }

    @Test
    fun `invalidates remote feed before scheduling refresh when remote access is available`() = runTest {
        coEvery { welcomeUseCase.getWelcomeStatus() } returns WelcomeStatus(
            permissions = LocalPermissions.Granted,
            refreshToken = ServerTokenModel.ValidModel("token"),
        )

        val mutations = with(RefreshFeed) { context.handle(FeedState()).toList() }

        assertEquals(listOf(StartRefreshing, StopRefreshing), mutations)
        verify { localMediaWorkScheduler.scheduleLocalMediaSyncNowIfNotRunning() }
        verifyOrder {
            feedUseCase.invalidateRemoteFeed()
            feedWorkScheduler.scheduleFeedRefreshNow()
        }
    }

    @Test
    fun `does not refresh remote feed without remote access`() = runTest {
        coEvery { welcomeUseCase.getWelcomeStatus() } returns WelcomeStatus(
            permissions = LocalPermissions.Granted,
            refreshToken = ServerTokenModel.NotFoundModel,
        )

        val mutations = with(RefreshFeed) { context.handle(FeedState()).toList() }

        assertEquals(listOf(StartRefreshing, StopRefreshing), mutations)
        verify { localMediaWorkScheduler.scheduleLocalMediaSyncNowIfNotRunning() }
        verify(exactly = 0) { feedUseCase.invalidateRemoteFeed() }
        verify(exactly = 0) { feedWorkScheduler.scheduleFeedRefreshNow() }
    }
}
