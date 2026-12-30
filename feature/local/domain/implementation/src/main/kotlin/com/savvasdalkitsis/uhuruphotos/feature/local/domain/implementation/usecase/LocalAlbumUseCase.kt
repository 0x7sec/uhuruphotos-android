/*
Copyright 2022 Savvas Dalkitsis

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
package com.savvasdalkitsis.uhuruphotos.feature.local.domain.implementation.usecase

import com.github.michaelbull.result.getOr
import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.PredefinedCollageDisplayState
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.entities.media.DbRemoteMediaItemSummary
import com.savvasdalkitsis.uhuruphotos.feature.local.domain.api.usecase.LocalAlbumUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaCollectionModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaFolderOnDeviceModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.LocalMediaFolder
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.uploads.domain.api.usecase.UploadsUseCase
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.WelcomeUseCase
import com.savvasdalkitsis.uhuruphotos.feature.welcome.domain.api.usecase.flow
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.PlainTextPreferences
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.Preferences
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.get
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.set
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import se.ansman.dagger.auto.AutoBind
import javax.inject.Inject

@AutoBind
internal class LocalAlbumUseCase @Inject constructor(
    private val mediaUseCase: MediaUseCase,
    private val localMediaUseCase: LocalMediaUseCase,
    private val remoteMediaUseCase: RemoteMediaUseCase,
    private val uploadsUseCase: UploadsUseCase,
    private val welcomeUseCase: WelcomeUseCase,
    @PlainTextPreferences
    private val preferences: Preferences,
) : LocalAlbumUseCase {

    override fun observeLocalAlbum(albumId: Int): Flow<Pair<LocalMediaFolder, List<MediaCollectionModel>>> =
        combine(
            mediaUseCase.observeLocalAlbum(albumId),
            observeRemoteSummaries(),
            uploadsUseCase.observeUploadsInFlight(),
        ) { localMedia, remoteSummaries, uploads ->
            when (localMedia) {
                is MediaFolderOnDeviceModel.FoundModel -> {
                    val localItems = localMedia.folder.second
                    val remoteItems = matchingRemoteItems(localItems, remoteSummaries)
                    val merged = LocalAlbumMediaMerger(localItems, remoteItems, uploads).merge()
                    localMedia.folder.first to merged.toMediaCollections()
                }
                else -> null
            }
        }.filterNotNull().distinctUntilChanged()

    override suspend fun refreshLocalAlbum(albumId: Int) =
        localMediaUseCase.refreshLocalMediaFolder(albumId)

    override fun getLocalAlbumGalleryDisplay(albumId: Int): PredefinedCollageDisplayState =
        preferences.get(key(albumId), PredefinedCollageDisplayState.default)

    override fun setLocalAlbumGalleryDisplay(albumId: Int, galleryDisplay: PredefinedCollageDisplayState) {
        preferences.set(key(albumId), galleryDisplay)
    }

    override suspend fun getLocalAlbum(albumId: Int): List<MediaCollectionModel> =
        observeLocalAlbum(albumId).first().second

    private fun observeRemoteSummaries(): Flow<List<DbRemoteMediaItemSummary>> = welcomeUseCase.flow(
        withoutRemoteAccess = flowOf(emptyList()),
        withRemoteAccess = remoteMediaUseCase.observeAllRemoteMediaSummaries(),
    )

    private suspend fun matchingRemoteItems(
        localItems: List<MediaItemModel>,
        remoteSummaries: List<DbRemoteMediaItemSummary>,
    ): List<MediaItemModel> {
        if (localItems.isEmpty() || remoteSummaries.isEmpty()) return emptyList()
        val userId = localItems.first().mediaHash.userId
        val localHashes = localItems.mapTo(mutableSetOf()) { it.mediaHash }
        val matching = remoteSummaries.filter { summary ->
            MediaItemHashModel.fromRemoteMediaHash(summary.url, userId) in localHashes
        }
        if (matching.isEmpty()) return emptyList()
        return with(mediaUseCase) { matching.mapToMediaItems() }.getOr(emptyList())
    }

    private fun key(albumId: Int) = "localFolderGalleryDisplay/$albumId"

    private fun List<MediaItemModel>.toMediaCollections(): List<MediaCollectionModel> =
        groupBy { it.displayDayDate }
            .map { (date, items) ->
                MediaCollectionModel(
                    id = "local_album_$date",
                    unformattedDate = items.first().sortableDate,
                    displayTitle = date ?: "-",
                    mediaItems = items,
                    location = null,
                )
            }
}
