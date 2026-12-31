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
package com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.work

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.WorkerParameters
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.CurrentUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome.ALREADY_EXISTS
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadOutcome.UPLOADED
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadItem
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.log.api.log
import com.savvasdalkitsis.uhuruphotos.foundation.notification.api.ForegroundInfoBuilder
import com.savvasdalkitsis.uhuruphotos.foundation.notification.api.ForegroundNotificationWorker
import com.savvasdalkitsis.uhuruphotos.foundation.notification.api.NotificationChannels
import com.savvasdalkitsis.uhuruphotos.math.toProgressPercent
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.plurals
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.already_backed_up_x_items
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_complete
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_failed
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_failed_x_of_y
import uhuruphotos_android.foundation.strings.api.generated.resources.uploaded_x_items
import uhuruphotos_android.foundation.strings.api.generated.resources.uploading_to_uhuruphotos
import uhuruphotos_android.foundation.strings.api.generated.resources.x_of_x
import java.io.File

@HiltWorker
class SharedUploadsWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted private val params: WorkerParameters,
    private val sharedUploadUseCase: SharedUploadUseCase,
    private val uploadUseCase: UploadUseCase,
    private val foregroundInfoBuilder: ForegroundInfoBuilder,
) : ForegroundNotificationWorker<Nothing>(
    context,
    params,
    foregroundInfoBuilder,
    notificationTitle = string.uploading_to_uhuruphotos,
    notificationId = NOTIFICATION_ID,
    notificationChannelId = NotificationChannels.Uploads.id,
    cancelBroadcastReceiver = null,
) {
    private var uploadedCount = 0
    private var alreadyExistsCount = 0
    private var failedCount = 0

    override suspend fun work(): Result {
        val attempted = mutableSetOf<Long>()
        val failed = mutableListOf<Pair<SharedUploadItem, Throwable>>()
        while (true) {
            val items = sharedUploadUseCase.getPendingSharedUploads()
                .filterNot { it.id in attempted }
            if (items.isEmpty()) break
            for ((index, item) in items.withIndex()) {
                attempted += item.id
                uploadOne(item, index + 1, items.size)?.let { error ->
                    failed += item to error
                }
            }
        }
        failedCount = failed.size
        sharedUploadUseCase.cleanupOrphanedFiles()
        return when {
            failed.isEmpty() -> Result.success()
            params.runAttemptCount < MAX_RETRY_ATTEMPTS -> Result.retry()
            else -> {
                failed.forEach { (item, error) ->
                    sharedUploadUseCase.markSharedUploadFailed(item.id, error)
                }
                Result.failure()
            }
        }
    }

    private suspend fun uploadOne(
        item: SharedUploadItem,
        position: Int,
        total: Int,
    ): Throwable? {
        val xOfX = getString(string.x_of_x, position, total)
        val uploadItem = UploadItem(item.id, Uri.fromFile(File(item.filePath)).toString())
        updateProgress(0, xOfX)
        uploadUseCase.setCurrentUpload(CurrentUpload(uploadItem, 0f))

        val result = sharedUploadUseCase.uploadSharedItem(item.id) { current, size ->
            updateProgress(current, size, " ($xOfX)")
            uploadUseCase.setCurrentUpload(CurrentUpload(uploadItem, current.toProgressPercent(size)))
        }
        uploadUseCase.setCurrentUpload(null)
        return when {
            result.isOk -> {
                when (result.value) {
                    UPLOADED -> uploadedCount++
                    ALREADY_EXISTS -> alreadyExistsCount++
                }
                null
            }
            else -> {
                log(result.error) { "Failed to upload shared item ${item.displayName}" }
                result.error
            }
        }
    }

    override suspend fun getFinishedNotification(result: Result): Pair<Int, Notification>? {
        val total = uploadedCount + alreadyExistsCount + failedCount
        if (total == 0 || result == Result.retry()) return null
        val (title, text) = when {
            failedCount > 0 -> string.upload_failed to getString(
                string.upload_failed_x_of_y,
                failedCount,
                total,
            )
            uploadedCount > 0 -> string.upload_complete to getPluralString(
                plurals.uploaded_x_items,
                uploadedCount,
                uploadedCount,
            )
            else -> string.upload_complete to getPluralString(
                plurals.already_backed_up_x_items,
                alreadyExistsCount,
                alreadyExistsCount,
            )
        }
        return FINISHED_NOTIFICATION_ID to foregroundInfoBuilder.buildNotification<BroadcastReceiver>(
            context = applicationContext,
            title = title,
            channel = NotificationChannels.Uploads.id,
            showProgress = false,
            autoCancel = true,
            text = text,
        )
    }

    companion object {
        const val WORK_NAME = "sharedUploadFiles"
        private const val NOTIFICATION_ID = 1294
        private const val FINISHED_NOTIFICATION_ID = 1295
        private const val MAX_RETRY_ATTEMPTS = 4
    }
}
