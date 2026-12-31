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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class FilesStatusResponseData(
    @field:Json(name = "enabled") val enabled: Boolean = false,
    @field:Json(name = "username") val username: String = "",
    @field:Json(name = "base_path") val basePath: String = "/files",
    @field:Json(name = "user_root") val userRoot: String = "",
)

@JsonClass(generateAdapter = true)
data class CopypartyDirectoryResponseData(
    @field:Json(name = "dirs") val dirs: List<CopypartyEntryResponseData> = emptyList(),
    @field:Json(name = "files") val files: List<CopypartyEntryResponseData> = emptyList(),
    @field:Json(name = "srvinf") val serverInfo: String? = null,
    @field:Json(name = "perms") val perms: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CopypartyEntryResponseData(
    @field:Json(name = "href") val href: String = "",
    @field:Json(name = "sz") val size: Long = 0L,
    @field:Json(name = "ext") val ext: String = "",
    @field:Json(name = "ts") val timestamp: Long = 0L,
    @field:Json(name = "tags") val tags: Map<String, Any?> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class CopypartySearchResponseData(
    @field:Json(name = "hits") val hits: List<CopypartySearchHitResponseData> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CopypartySearchHitResponseData(
    @field:Json(name = "rp") val path: String = "",
    @field:Json(name = "sz") val size: Long = 0L,
    @field:Json(name = "ts") val timestamp: Long = 0L,
    @field:Json(name = "ext") val ext: String = "",
)

@JsonClass(generateAdapter = true)
data class Up2kHandshakeResponseData(
    @field:Json(name = "wark") val wark: String = "",
    @field:Json(name = "hash") val missingHashes: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class StagedFileUploadRecord(
    @field:Json(name = "id") val id: String,
    @field:Json(name = "userRoot") val userRoot: String,
    @field:Json(name = "targetRelativePath") val targetRelativePath: String,
    @field:Json(name = "fileName") val fileName: String,
    @field:Json(name = "filePath") val filePath: String,
    @field:Json(name = "sizeBytes") val sizeBytes: Long,
    @field:Json(name = "lastModifiedSeconds") val lastModifiedSeconds: Long,
)
