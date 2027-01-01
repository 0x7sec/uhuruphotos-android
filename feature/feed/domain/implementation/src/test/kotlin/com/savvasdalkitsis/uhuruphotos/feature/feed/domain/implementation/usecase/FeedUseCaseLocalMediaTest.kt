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
package com.savvasdalkitsis.uhuruphotos.feature.feed.domain.implementation.usecase

import app.cash.turbine.test
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.portfolio.PortfolioItems
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.api.model.FeedFetchTypeModel
import com.savvasdalkitsis.uhuruphotos.feature.feed.domain.implementation.repository.FeedRepository
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaCollectionModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemInstanceModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemSyncStateModel.SYNCED
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.portfolio.domain.api.usecase.PortfolioUseCase
import com.savvasdalkitsis.uhuruphotos.feature.uploads.domain.api.usecase.UploadsUseCase
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.WelcomeUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.group.api.model.Group
import com.savvasdalktsis.uhuruphotos.feature.download.domain.api.usecase.DownloadUseCase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedUseCaseLocalMediaTest {

    private val portfolioUseCase: PortfolioUseCase = mockk<PortfolioUseCase>().defaults()
    private val mediaUseCase: MediaUseCase = mockk<MediaUseCase>().defaults()
    private val feedRepository: FeedRepository = mockk<FeedRepository>().defaults()
    private val underTest = FeedUseCase(
        feedRepository,
        unsharedFeeds(),
        mediaUseCase,
        mockk(relaxed = true),
        mockk<DownloadUseCase>().defaults(),
        mockk<UploadsUseCase>().defaults(),
        mockk(),
        mockk<WelcomeUseCase>().defaults(),
        portfolioUseCase,
    )

    @Test
    fun `shows an individually published item once after it moved into a published folder`() = runTest {
        mediaUseCase.returnsLocalMedia(
            primaryFolder = localFolder(100) to emptyList(),
            mediaFolders = listOf(localFolder(102) to listOf(localMediaItem(5, "day1"))),
        )
        portfolioUseCase.hasPublishedPortfolio(102)
        every { portfolioUseCase.observeIndividualPortfolioItems() } returns flowOf(listOf(PortfolioItems(5, 101)))

        assertFeed(mediaCollection("local_media_collection_day1", "day1", local(5)))
    }

    @Test
    fun `keeps a device video apart from a server photo with the same content hash`() = runTest {
        val hash = MediaItemHashModel.fromRemoteMediaHash("hash", 0)
        val video = MediaItemInstanceModel(MediaIdModel.LocalIdModel(2, 0, true, "", "", hash), hash, displayDayDate = "day1")
        feedRepository.returnsRemoteFeed("day1" to listOf(mediaItem("1", hash = "hash")))
        mediaUseCase.returnsLocalMedia(primaryFolder = localFolder(100) to listOf(video))

        assertFeed(
            MediaCollectionModel("day1", listOf(mediaItem(remote("1", hash = "hash"), "day1").copy(mediaHash = hash), video), "day1"),
        )
    }

    @Test
    fun `matches a local photo whose local date matches an earlier remote day before adding local only items`() = runTest {
        val sharedHash = MediaItemHashModel.fromRemoteMediaHash("sharedHash", 0)
        val localCopy = MediaItemInstanceModel(
            id = MediaIdModel.LocalIdModel(2, 0, false, "", "", sharedHash),
            mediaHash = sharedHash,
            displayDayDate = "day2",
        )
        feedRepository.returnsRemoteFeed(
            "day2" to listOf(mediaItem("other")),
            "day1" to listOf(mediaItem("remote", hash = "sharedHash")),
        )
        mediaUseCase.returnsLocalMedia(primaryFolder = localFolder(100) to listOf(localCopy))

        assertFeed(
            mediaCollection("day2", remote("other")),
            MediaCollectionModel(
                id = "day1",
                mediaItems = listOf(
                    mediaGroup(
                        mediaItem(remote("remote", hash = "sharedHash"), "day1").copy(mediaHash = sharedHash),
                        localCopy,
                    )
                ),
                displayTitle = "day1",
            ),
        )
    }

    @Test
    fun `matches a remote photo with a restored copy in an unpublished folder without listing unrelated items`() = runTest {
        val restoredHash = MediaItemHashModel.fromRemoteMediaHash("restoredHash", 0)
        val restoredCopy = MediaItemInstanceModel(
            id = MediaIdModel.LocalIdModel(10, 200, false, "content://media/10", "", restoredHash),
            mediaHash = restoredHash,
            displayDayDate = "today",
        )
        val unrelatedLocal = localMediaItem(11, "today")
        feedRepository.returnsRemoteFeed("day1" to listOf(mediaItem("1", hash = "restoredHash")))
        mediaUseCase.returnsLocalMedia(
            primaryFolder = localFolder(100) to emptyList(),
            mediaFolders = listOf(localFolder(200) to listOf(restoredCopy, unrelatedLocal)),
        )

        underTest.observeFeed(FeedFetchTypeModel.ALL, false).test {
            val collections = awaitItem()
            assertEquals(
                listOf(
                    MediaCollectionModel(
                        id = "day1",
                        mediaItems = listOf(
                            mediaGroup(
                                mediaItem(remote("1", hash = "restoredHash"), "day1").copy(mediaHash = restoredHash),
                                restoredCopy,
                            )
                        ),
                        displayTitle = "day1",
                    )
                ),
                collections,
            )
            assertEquals(SYNCED, collections.single().mediaItems.single().id.syncState)
            awaitComplete()
        }
    }

    @Test
    fun `matches a remote photo with both primary and unpublished local copies without duplicating primary`() = runTest {
        val sharedHash = MediaItemHashModel.fromRemoteMediaHash("sharedHash", 0)
        val primaryCopy = MediaItemInstanceModel(
            id = MediaIdModel.LocalIdModel(10, 100, false, "content://media/10", "", sharedHash),
            mediaHash = sharedHash,
            displayDayDate = "day2",
        )
        val restoredCopy = MediaItemInstanceModel(
            id = MediaIdModel.LocalIdModel(11, 200, false, "content://media/11", "", sharedHash),
            mediaHash = sharedHash,
            displayDayDate = "day3",
        )
        feedRepository.returnsRemoteFeed("day1" to listOf(mediaItem("1", hash = "sharedHash")))
        mediaUseCase.returnsLocalMedia(
            primaryFolder = localFolder(100) to listOf(primaryCopy),
            mediaFolders = listOf(localFolder(200) to listOf(restoredCopy)),
        )

        assertFeed(
            MediaCollectionModel(
                id = "day1",
                mediaItems = listOf(
                    mediaGroup(
                        mediaItem(remote("1", hash = "sharedHash"), "day1").copy(mediaHash = sharedHash),
                        primaryCopy,
                        restoredCopy,
                    )
                ),
                displayTitle = "day1",
            )
        )
    }

    @Test
    fun `matches an undated remote photo with a dated restored local copy`() = runTest {
        val restoredHash = MediaItemHashModel.fromRemoteMediaHash("undatedHash", 0)
        val restoredCopy = MediaItemInstanceModel(
            id = MediaIdModel.LocalIdModel(12, 200, false, "content://media/12", "", restoredHash),
            mediaHash = restoredHash,
            displayDayDate = "today",
        )
        every {
            feedRepository.observeRemoteMediaCollectionsByDate(FeedFetchTypeModel.ONLY_WITHOUT_DATES, false)
        } returns flowOf(Group(mapOf("" to listOf(mediaItem("1", hash = "undatedHash")))))
        mediaUseCase.returnsLocalMedia(
            primaryFolder = localFolder(100) to emptyList(),
            mediaFolders = listOf(localFolder(200) to listOf(restoredCopy)),
        )

        underTest.observeFeed(FeedFetchTypeModel.ONLY_WITHOUT_DATES, false).test {
            val collections = awaitItem()
            assertEquals(SYNCED, collections.single().mediaItems.single().id.syncState)
            awaitComplete()
        }
    }

    private suspend fun assertFeed(vararg collections: MediaCollectionModel) {
        underTest.observeFeed(FeedFetchTypeModel.ALL, false).test {
            assertEquals(collections.toList(), awaitItem())
            awaitComplete()
        }
    }
}
