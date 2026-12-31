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
package com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model

enum class SharedUploadStatus {
    QUEUED,
    PROCESSING,
    FAILED,
}

data class SharedUploadItem(
    val id: Long,
    val displayName: String,
    val filePath: String,
    val mimeType: String,
    val size: Long,
    val md5: String,
    val status: SharedUploadStatus,
    val error: String?,
)

data class SharedMediaInput(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

data class SharedUploadEnqueueResult(
    val queuedCount: Int,
    val failedCount: Int,
)

enum class SharedUploadOutcome {
    UPLOADED,
    ALREADY_EXISTS,
}
