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

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.coroutines.coroutineBinding
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.media.upload.SharedUploadItems
import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.user.User
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.usecase.RemoteMediaUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedMediaInput
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadEnqueueResult
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome.ALREADY_EXISTS
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome.UPLOADED
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadStatus
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.work.UploadWorkScheduler
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.api.usecase.UserUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.log
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.runCatchingWithLog
import com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.repository.SharedUploadRepository
import com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.service.http.UploadService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody.Part.Companion.createFormData
import se.ansman.dagger.auto.AutoBind
import java.io.File
import javax.inject.Inject

@AutoBind
class SharedUploadUseCase @Inject constructor(
    private val sharedUploadRepository: SharedUploadRepository,
    private val sharedMediaStager: SharedMediaStager,
    private val userUseCase: UserUseCase,
    private val remoteMediaUseCase: RemoteMediaUseCase,
    private val chunkedUploader: ChunkedUploader,
    private val uploadService: UploadService,
    private val uploadWorkScheduler: UploadWorkScheduler,
) : SharedUploadUseCase {

    override suspend fun stageAndEnqueue(
        items: List<SharedMediaInput>,
        onProgress: suspend (completed: Int, total: Int) -> Unit,
    ): SharedUploadEnqueueResult = withContext(Dispatchers.IO) {
        val stagingDir = sharedUploadRepository.stagingDir()
        var queued = 0
        var failed = 0
        val total = items.size
        items.forEachIndexed { index, input ->
            onProgress(index + 1, total)
            try {
                val id = sharedUploadRepository.nextId()
                val staged = sharedMediaStager.stage(input, stagingDir, id)
                sharedUploadRepository.insert(
                    SharedUploadItems(
                        id = id,
                        displayName = staged.displayName,
                        filePath = staged.filePath,
                        mimeType = input.mimeType,
                        size = staged.size,
                        md5 = staged.md5,
                        offset = 0L,
                        completed = false,
                        uploadId = "",
                        status = SharedUploadStatus.QUEUED.name,
                        error = null,
                    )
                )
                queued++
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                log(t) { "Failed to stage shared media ${input.displayName}" }
                failed++
            }
        }
        if (queued > 0) {
            uploadWorkScheduler.scheduleSharedUploads()
        }
        SharedUploadEnqueueResult(queuedCount = queued, failedCount = failed)
    }

    override suspend fun getPendingSharedUploads(): List<SharedUploadItem> =
        sharedUploadRepository.getPending()

    override fun observeSharedUploads(): Flow<List<SharedUploadItem>> =
        sharedUploadRepository.observeAll()

    override suspend fun uploadSharedItem(
        itemId: Long,
        progress: suspend (current: Long, total: Long) -> Unit,
    ): Result<SharedUploadOutcome, Throwable> = coroutineBinding {
        val row = sharedUploadRepository.get(itemId)
            ?: Err(IllegalArgumentException("Shared upload item not found: $itemId")).bind()
        val user = userUseCase.getRemoteUserOrRefresh().bind()
        val hash = MediaItemHashModel(Md5Hash(row.md5), user.id)
        if (remoteMediaUseCase.exists(hash).bind()) {
            sharedUploadRepository.delete(row.id)
            ALREADY_EXISTS
        } else {
            val photoId = uploadFileAndComplete(row, user, progress).bind()
            sharedUploadRepository.deleteStagedFile(row.filePath)
            sharedUploadRepository.setStatus(row.id, SharedUploadStatus.PROCESSING)
            uploadWorkScheduler.schedulePostUploadProcessing(hash, row.id, photoId)
            UPLOADED
        }
    }

    private suspend fun uploadFileAndComplete(
        row: SharedUploadItems,
        user: User,
        progress: suspend (current: Long, total: Long) -> Unit,
    ): Result<String?, Throwable> = coroutineBinding {
        val file = File(row.filePath)
        if (!file.exists()) {
            Err(IllegalStateException("Staged upload file missing: ${row.displayName}")).bind()
        }
        var currentUploadId = row.uploadId
        if (!row.completed) {
            chunkedUploader.uploadFileInChunks(
                file = file,
                totalSize = row.size,
                user = user,
                initialOffset = row.offset,
                currentUploadId = { currentUploadId },
                onChunkUploaded = { offset, uploadId ->
                    currentUploadId = uploadId
                    sharedUploadRepository.updateOffset(row.id, offset)
                    sharedUploadRepository.updateUploadId(row.id, uploadId)
                },
                progress = progress,
            ).bind()
        }
        completeUpload(row, currentUploadId, user).bind()
    }

    private suspend fun completeUpload(
        row: SharedUploadItems,
        uploadId: String,
        user: User,
    ): Result<String?, Throwable> = runCatchingWithLog {
        sharedUploadRepository.setCompleted(row.id)
        val resolvedUploadId = uploadId.ifEmpty {
            throw IllegalStateException("Upload id not found for shared item ${row.id}")
        }
        uploadService.completeUpload(
            uploadId = createFormData("upload_id", resolvedUploadId),
            user = createFormData("user", user.id.toString()),
            md5 = createFormData("md5", row.md5),
            filename = createFormData("filename", row.displayName),
        ).photoId
    }

    override fun markSharedUploadFailed(itemId: Long, error: Throwable?) {
        sharedUploadRepository.delete(itemId)
    }

    override fun removeSharedUpload(itemId: Long) {
        sharedUploadRepository.delete(itemId)
    }

    override fun cleanupOrphanedFiles() {
        sharedUploadRepository.cleanupOrphanedFiles()
    }
}
