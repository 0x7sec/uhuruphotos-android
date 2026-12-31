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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.work

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.WorkerParameters
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.repository.FilesUploadRepository
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.CopypartyApiClient
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response.StagedFileUploadRecord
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
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_complete
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_failed
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_failed_x_of_y
import uhuruphotos_android.foundation.strings.api.generated.resources.uploaded_x_files
import uhuruphotos_android.foundation.strings.api.generated.resources.uploading_files
import uhuruphotos_android.foundation.strings.api.generated.resources.x_of_x
import java.io.File

@HiltWorker
class FilesUploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted private val params: WorkerParameters,
    private val repository: FilesUploadRepository,
    private val apiClient: CopypartyApiClient,
    private val foregroundInfoBuilder: ForegroundInfoBuilder,
) : ForegroundNotificationWorker<Nothing>(
    context,
    params,
    foregroundInfoBuilder,
    notificationTitle = string.uploading_files,
    notificationId = NOTIFICATION_ID,
    notificationChannelId = NotificationChannels.Uploads.id,
    cancelBroadcastReceiver = null,
) {
    private var uploadedCount = 0
    private var failedCount = 0

    override suspend fun work(): Result {
        val attempted = mutableSetOf<String>()
        val failed = mutableListOf<StagedFileUploadRecord>()
        while (true) {
            val pending = repository.getPendingRecords().filterNot { it.id in attempted }
            if (pending.isEmpty()) break
            for ((index, record) in pending.withIndex()) {
                attempted += record.id
                if (!uploadRecord(record, index + 1, pending.size)) {
                    failed += record
                }
            }
        }
        failedCount = failed.size
        return when {
            failed.isEmpty() -> Result.success()
            params.runAttemptCount < MAX_RETRIES -> Result.retry()
            else -> {
                failed.forEach { repository.markFailed(it.id) }
                Result.failure()
            }
        }
    }

    private suspend fun uploadRecord(
        record: StagedFileUploadRecord,
        position: Int,
        total: Int,
    ): Boolean {
        val xOfX = getString(string.x_of_x, position, total)
        val file = File(record.filePath)
        if (!file.exists()) {
            repository.markFailed(record.id)
            return false
        }
        updateProgress(0, "${record.fileName} ($xOfX)")
        repository.updateProgress(record.id, 0f)
        return try {
            apiClient.uploadFile(
                userRoot = record.userRoot,
                targetRelativePath = record.targetRelativePath,
                file = file,
                fileName = record.fileName,
                lastModifiedSeconds = record.lastModifiedSeconds,
            ) { uploaded, size ->
                updateProgress(uploaded, size, " ($xOfX)")
                repository.updateProgress(record.id, uploaded.toProgressPercent(size))
            }
            repository.markCompleted(record.id)
            uploadedCount++
            true
        } catch (t: Throwable) {
            log(t) { "Failed uploading file ${record.fileName}" }
            false
        }
    }

    override suspend fun getFinishedNotification(result: Result): Pair<Int, Notification>? {
        val total = uploadedCount + failedCount
        if (total == 0 || result == Result.retry()) return null
        val (title, text) = if (failedCount > 0) {
            string.upload_failed to getString(string.upload_failed_x_of_y, failedCount, total)
        } else {
            string.upload_complete to getPluralString(plurals.uploaded_x_files, uploadedCount, uploadedCount)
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
        const val WORK_NAME = "copypartyFilesUpload"
        private const val NOTIFICATION_ID = 1296
        private const val FINISHED_NOTIFICATION_ID = 1297
        private const val MAX_RETRIES = 4
    }
}
