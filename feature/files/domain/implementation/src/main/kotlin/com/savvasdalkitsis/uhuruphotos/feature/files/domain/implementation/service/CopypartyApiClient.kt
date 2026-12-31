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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.TokenRefreshOkHttpClient
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileEntryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesDirectoryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response.CopypartyDirectoryResponseData
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response.CopypartyEntryResponseData
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response.CopypartySearchResponseData
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response.FilesStatusResponseData
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject

class CopypartyApiClient @Inject constructor(
    @TokenRefreshOkHttpClient
    private val okHttpClient: OkHttpClient,
    private val serverUseCase: ServerUseCase,
    private val moshi: Moshi,
    private val up2kUploader: Up2kUploader,
) {
    private val statusAdapter = moshi.adapter(FilesStatusResponseData::class.java)
    private val dirAdapter = moshi.adapter(CopypartyDirectoryResponseData::class.java)
    private val searchAdapter = moshi.adapter(CopypartySearchResponseData::class.java)
    private val mapAdapter = moshi.adapter<Map<String, Any>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val folderSearcher = CopypartyFolderSearcher()

    fun activeServerUrl(): String? =
        (serverUseCase.getActiveServerUrl() ?: serverUseCase.getServerUrl())
            ?.trimEnd('/')
            ?.takeIf { it.isNotBlank() }

    fun checkStatus(): FilesStatusModel {
        val baseUrl = activeServerUrl() ?: return FilesStatusModel.Unauthenticated
        val request = Request.Builder().url("$baseUrl/api/files-status/").get().build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    200 -> parseStatus(response.body?.string().orEmpty())
                    401, 403 -> FilesStatusModel.Unauthenticated
                    404 -> FilesStatusModel.Unavailable
                    else -> FilesStatusModel.Offline
                }
            }
        } catch (_: IOException) {
            FilesStatusModel.Offline
        }
    }

    fun listDirectory(userRoot: String, relativePath: String): FilesDirectoryModel {
        val baseUrl = requireBaseUrl()
        val normalized = CopypartyPathEncoder.normalizeRelativePath(relativePath)
        val encodedPath = CopypartyPathEncoder.encodeFullPath(userRoot, normalized, trailingSlash = true)
        val request = Request.Builder().url("$baseUrl$encodedPath?ls&j").get().build()
        val parsed = okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("List failed (${response.code})")
            dirAdapter.fromJson(raw) ?: throw IOException("Invalid directory JSON")
        }
        val dirs = parsed.dirs.map { it.toModel(baseUrl, userRoot, normalized, isDirectory = true) }
        val files = parsed.files.map { it.toModel(baseUrl, userRoot, normalized, isDirectory = false) }
        return FilesDirectoryModel(
            relativePath = normalized,
            entries = dirs + files,
            storageSummary = CopypartyPathEncoder.stripHtml(parsed.serverInfo),
            canWrite = "write" in parsed.perms,
            canMove = "move" in parsed.perms,
            canDelete = "delete" in parsed.perms,
        )
    }

    fun search(userRoot: String, query: String): List<FileEntryModel> {
        val tokens = CopypartyPathEncoder.searchTokens(query)
        if (tokens.isEmpty()) return emptyList()
        val (fileHits, rawHitPaths) = searchFiles(userRoot, CopypartyPathEncoder.buildSearchQuery(query), tokens)
        val folderHits = folderSearcher.findMatchingFolders(userRoot, tokens, rawHitPaths) { relative ->
            listDirectory(userRoot, relative)
        }
        return folderHits + fileHits
    }

    private fun searchFiles(
        userRoot: String,
        dslQuery: String,
        tokens: List<String>,
    ): Pair<List<FileEntryModel>, List<String>> {
        val baseUrl = requireBaseUrl()
        val encodedRoot = CopypartyPathEncoder.encodeFullPath(userRoot, "", trailingSlash = true)
        val body = mapAdapter.toJson(mapOf("q" to dslQuery, "n" to 1000)).toRequestBody(TEXT_PLAIN)
        val request = Request.Builder().url("$baseUrl$encodedRoot?srch").post(body).build()
        val parsed = okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("Search failed (${response.code})")
            searchAdapter.fromJson(raw) ?: throw IOException("Invalid search JSON")
        }
        val rootPrefix = "/" + userRoot.trim('/') + "/"
        val rawPaths = mutableListOf<String>()
        val files = parsed.hits.mapNotNull { hit ->
            val cleanFull = "/" + CopypartyPathEncoder.decodeHrefName(hit.path).trimStart('/')
            val relative = cleanFull.removePrefix(rootPrefix).trim('/')
            val name = relative.substringAfterLast('/')
            if (name.isEmpty()) return@mapNotNull null
            rawPaths += relative
            if (!CopypartyPathEncoder.matchesEntryQuery(name, relative, tokens)) {
                return@mapNotNull null
            }
            val encodedPath = CopypartyPathEncoder.encodeFullPath(userRoot, relative, trailingSlash = false)
            FileEntryModel(
                name = name,
                relativePath = relative,
                downloadPath = encodedPath,
                thumbnailUrl = thumbnailUrl(baseUrl, encodedPath, hit.ext, isDirectory = false),
                isDirectory = false,
                sizeBytes = hit.size,
                modifiedEpochSeconds = hit.timestamp,
                extension = hit.ext.lowercase(),
            )
        }
        return files to rawPaths
    }

    fun createFolder(userRoot: String, parentRelativePath: String, folderName: String) {
        val baseUrl = requireBaseUrl()
        val safeName = CopypartyPathEncoder.sanitizeSingleName(folderName)
        if (safeName.isEmpty()) throw IllegalArgumentException("Folder name cannot be empty")
        val encodedParent = CopypartyPathEncoder.encodeFullPath(userRoot, parentRelativePath, trailingSlash = true)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("act", "mkdir")
            .addFormDataPart("name", safeName)
            .build()
        val request = Request.Builder().url("$baseUrl$encodedParent").post(body).build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Create folder failed (${response.code})")
        }
        folderSearcher.invalidate()
    }

    fun rename(userRoot: String, entry: FileEntryModel, newName: String) {
        val baseUrl = requireBaseUrl()
        val safeName = CopypartyPathEncoder.sanitizeSingleName(newName)
        if (safeName.isEmpty()) throw IllegalArgumentException("Name cannot be empty")
        val targetRelative = CopypartyPathEncoder.joinRelative(
            CopypartyPathEncoder.parentOf(entry.relativePath),
            safeName,
        )
        val sourcePath = CopypartyPathEncoder.encodeFullPath(userRoot, entry.relativePath, entry.isDirectory)
        val destinationPath = CopypartyPathEncoder.encodeFullPath(userRoot, targetRelative, entry.isDirectory)
        val request = Request.Builder()
            .url("$baseUrl$sourcePath")
            .method("MOVE", ByteArray(0).toRequestBody(null))
            .header("Destination", destinationPath)
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Rename failed (${response.code})")
        }
        folderSearcher.invalidate()
    }

    fun delete(userRoot: String, entry: FileEntryModel) {
        val baseUrl = requireBaseUrl()
        val targetPath = CopypartyPathEncoder.encodeFullPath(userRoot, entry.relativePath, entry.isDirectory)
        val request = Request.Builder().url("$baseUrl$targetPath").delete().build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Delete failed (${response.code})")
        }
        folderSearcher.invalidate()
    }

    suspend fun uploadFile(
        userRoot: String,
        targetRelativePath: String,
        file: File,
        fileName: String,
        lastModifiedSeconds: Long,
        onProgress: suspend (uploadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val baseUrl = requireBaseUrl()
        val encodedDir = CopypartyPathEncoder.encodeFullPath(userRoot, targetRelativePath, trailingSlash = true)
        up2kUploader.upload("$baseUrl$encodedDir", file, fileName, lastModifiedSeconds, onProgress)
    }

    fun downloadToFile(downloadPath: String, destination: File) {
        val baseUrl = requireBaseUrl()
        val request = Request.Builder().url("$baseUrl$downloadPath").get().build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Download failed (${response.code})")
            val stream = response.body?.byteStream() ?: throw IOException("Empty download body")
            destination.parentFile?.mkdirs()
            stream.use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                    output.flush()
                }
            }
        }
    }

    private fun parseStatus(raw: String): FilesStatusModel {
        val data = statusAdapter.fromJson(raw) ?: return FilesStatusModel.Unavailable
        if (!data.enabled || data.userRoot.isBlank()) return FilesStatusModel.Unavailable
        return FilesStatusModel.Available(
            username = data.username,
            basePath = data.basePath,
            userRoot = data.userRoot,
        )
    }

    private fun CopypartyEntryResponseData.toModel(
        baseUrl: String,
        userRoot: String,
        parentRelative: String,
        isDirectory: Boolean,
    ): FileEntryModel {
        val name = CopypartyPathEncoder.decodeHrefName(href)
        val relative = CopypartyPathEncoder.joinRelative(parentRelative, name)
        val encodedPath = CopypartyPathEncoder.encodeFullPath(userRoot, relative, isDirectory)
        val cleanExt = if (isDirectory) "" else ext.lowercase()
        val count = (tags[".files"] as? Number)?.toInt()
        return FileEntryModel(
            name = name,
            relativePath = relative,
            downloadPath = encodedPath,
            thumbnailUrl = thumbnailUrl(baseUrl, encodedPath, cleanExt, isDirectory),
            isDirectory = isDirectory,
            sizeBytes = size,
            modifiedEpochSeconds = timestamp,
            extension = cleanExt,
            itemCount = count,
        )
    }

    private fun thumbnailUrl(
        baseUrl: String,
        encodedPath: String,
        ext: String,
        isDirectory: Boolean,
    ): String? = if (!isDirectory && CopypartyPathEncoder.supportsThumbnail(ext)) {
        "$baseUrl$encodedPath?th=w"
    } else {
        null
    }

    private fun requireBaseUrl(): String =
        activeServerUrl() ?: throw IllegalStateException("No active server configured")

    private companion object {
        val TEXT_PLAIN = "text/plain; charset=utf-8".toMediaType()
    }
}
