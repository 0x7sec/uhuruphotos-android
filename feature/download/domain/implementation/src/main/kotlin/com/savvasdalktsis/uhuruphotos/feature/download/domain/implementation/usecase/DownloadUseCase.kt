/*
Copyright 2023 Savvas Dalkitsis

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
package com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.usecase

import android.app.DownloadManager
import android.app.DownloadManager.Query
import android.app.DownloadManager.STATUS_PENDING
import android.app.DownloadManager.STATUS_RUNNING
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.github.michaelbull.result.onFailure
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.TokenRefreshOkHttpClient
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.AuthenticationUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.lightbox.LightboxDetailsQueries
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.usecase.MediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.usecase.LocalMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.service.http.response.deserializePaths
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.coroutines.api.asyncReturn
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.andThenTry
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.log
import com.savvasdalkitsis.uhuruphotos.foundation.result.api.SimpleResult
import com.savvasdalktsis.uhuruphotos.feature.download.domain.api.usecase.DownloadUseCase
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.DownloadId
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.DownloadingRepository
import com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.repository.MediaId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import se.ansman.dagger.auto.AutoBind
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@AutoBind
@Singleton
internal class DownloadUseCase internal constructor(
    private val downloadManager: DownloadManager,
    private val downloadingRepository: DownloadingRepository,
    private val mediaUseCase: MediaUseCase,
    private val localMediaUseCase: LocalMediaUseCase,
    private val remoteMediaUseCase: RemoteMediaUseCase,
    private val lightboxDetailsQueries: LightboxDetailsQueries,
    private val authenticationUseCase: AuthenticationUseCase,
    private val serverUseCase: ServerUseCase,
    private val okHttpClient: OkHttpClient,
    private val mediaWriter: RestoredMediaWriter,
) : DownloadUseCase {

    @Inject
    constructor(
        downloadManager: DownloadManager,
        downloadingRepository: DownloadingRepository,
        mediaUseCase: MediaUseCase,
        localMediaUseCase: LocalMediaUseCase,
        remoteMediaUseCase: RemoteMediaUseCase,
        lightboxDetailsQueries: LightboxDetailsQueries,
        authenticationUseCase: AuthenticationUseCase,
        serverUseCase: ServerUseCase,
        @TokenRefreshOkHttpClient
        okHttpClient: OkHttpClient,
        mediaStoreWriter: RestoredMediaStoreWriter,
    ) : this(
        downloadManager = downloadManager,
        downloadingRepository = downloadingRepository,
        mediaUseCase = mediaUseCase,
        localMediaUseCase = localMediaUseCase,
        remoteMediaUseCase = remoteMediaUseCase,
        lightboxDetailsQueries = lightboxDetailsQueries,
        authenticationUseCase = authenticationUseCase,
        serverUseCase = serverUseCase,
        okHttpClient = okHttpClient,
        mediaWriter = mediaStoreWriter,
    )

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queuing = AtomicInteger()
    private val inFlightIds = ConcurrentHashMap.newKeySet<String>()

    override suspend fun scheduleMediaDownload(ids: Collection<RemoteIdModel>) {
        log { "Queuing download of media items [$ids]" }
        if (ids.isEmpty()) return
        val job = downloadScope.launch {
            queuing.incrementAndGet()
            try {
                downloadAll(ids)
            } finally {
                queuing.decrementAndGet()
            }
        }
        job.join()
    }

    private suspend fun downloadAll(ids: Collection<RemoteIdModel>) {
        for (id in ids) {
            inFlightIds.add(id.value)
            downloadingRepository.setDownloading(MediaId(id.value), QUEUING)
        }
        for (id in ids) {
            try {
                downloadSingle(id).onFailure { error ->
                    log(error) { "Failed to download media item ${id.value}" }
                }
            } finally {
                inFlightIds.remove(id.value)
                downloadingRepository.removeDownloading(MediaId(id.value))
            }
        }
    }

    private suspend fun downloadSingle(id: RemoteIdModel): SimpleResult =
        mediaUseCase.refreshDetailsNowIfMissing(id).andThenTry {
            authenticationUseCase.authenticationStatus()
            val urls = candidateUrls(id)
            require(urls.isNotEmpty()) { "No HTTP or HTTPS server URL configured" }
            val remotePath = remoteMediaUseCase.observeRemoteMediaItemDetails(id.value)
                .firstOrNull()?.imagePath?.deserializePaths?.firstOrNull()
            val destination = DownloadDestinationResolver.resolve(
                remotePath = remotePath,
                fallbackId = id.value,
                isVideo = id.isVideo,
            )
            val saved = downloadFromCandidates(urls, destination, id.isVideo)
            recordRestoredLocalPath(id, saved)
        }

    private fun downloadFromCandidates(
        urls: List<String>,
        destination: DownloadDestination,
        isVideo: Boolean,
    ): SavedRestoredMedia {
        var lastError: Throwable? = null
        for (url in urls) {
            try {
                return downloadFromUrl(url, destination, isVideo)
            } catch (e: IOException) {
                log(e) { "Restore download failed from $url" }
                lastError = e
            }
        }
        throw lastError ?: IOException("Failed to download ${destination.title}")
    }

    private fun downloadFromUrl(
        url: String,
        destination: DownloadDestination,
        isVideo: Boolean,
    ): SavedRestoredMedia {
        val request = Request.Builder().url(url).get().build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} downloading $url")
            }
            val body = response.body ?: throw IOException("Empty response downloading $url")
            return mediaWriter.save(body.byteStream(), destination, isVideo)
        }
    }

    private suspend fun recordRestoredLocalPath(
        id: RemoteIdModel,
        saved: SavedRestoredMedia,
    ) {
        lightboxDetailsQueries.touch(id.mediaHash.md5.value)
        lightboxDetailsQueries.updateLocalPath(
            localPaths = saved.localPath,
            md5 = id.mediaHash.md5.value,
        )
        if (saved.mediaStoreId != null) {
            localMediaUseCase.refreshLocalMediaItem(saved.mediaStoreId, id.isVideo)
        } else {
            localMediaUseCase.refreshAll()
        }
    }

    private fun candidateUrls(id: RemoteIdModel): List<String> = buildList {
        val active = serverUseCase.getActiveServerUrl()?.trim()?.takeIf { it.isHttpUrl() }?.removeSuffix("/")
        val primary = serverUseCase.getServerUrl()?.trim()?.takeIf { it.isHttpUrl() }?.removeSuffix("/")
        val public = serverUseCase.getPublicServerUrl()?.trim()?.takeIf { it.isHttpUrl() }?.removeSuffix("/")
        for (base in listOfNotNull(active, primary, public).distinct()) {
            val url = id.fullResUri(base)
            if (url.isHttpUrl()) add(url)
        }
    }

    override suspend fun getDownloading(): Set<String> = asyncReturn {
        downloadingRepository.getAll().executeAsList().toSet()
    }

    override fun observeDownloading(): Flow<Set<String>> = downloadingRepository.getAll()
        .asFlow().mapToList(Dispatchers.IO).distinctUntilChanged().map { it.toSet() }

    override suspend fun clearFailuresAndStale() {
        val active = getActive() ?: return
        (downloadingRepository.getAllDownloadIds() - active - stillQueuing())
            .forEach {
                downloadingRepository.removeDownloading(DownloadId(it))
            }
    }

    private fun stillQueuing(): Set<Long> =
        if (queuing.get() > 0 || inFlightIds.isNotEmpty()) setOf(QUEUING.id) else emptySet()

    private fun getActive(): Set<Long>? =
        downloadManager.query(
            Query().setFilterByStatus(STATUS_RUNNING or STATUS_PENDING)
        )?.use { cursor ->
            buildSet {
                while (cursor.moveToNext()) {
                    val index = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
                    if (index >= 0) {
                        add(cursor.getLong(index))
                    }
                }
            }
        }

    private fun String.isHttpUrl(): Boolean =
        startsWith("http://", ignoreCase = true) || startsWith("https://", ignoreCase = true)

    private companion object {
        val QUEUING = DownloadId(-1)
    }
}
