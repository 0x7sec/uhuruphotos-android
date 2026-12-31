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
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service.http.response.Up2kHandshakeResponseData
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject

class Up2kUploader @Inject constructor(
    @TokenRefreshOkHttpClient
    private val okHttpClient: OkHttpClient,
    private val moshi: Moshi,
) {
    private val handshakeAdapter = moshi.adapter(Up2kHandshakeResponseData::class.java)
    private val mapAdapter = moshi.adapter<Map<String, Any>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    suspend fun upload(
        directoryUrl: String,
        file: File,
        fileName: String,
        lastModifiedSeconds: Long,
        onProgress: suspend (uploadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val totalSize = file.length()
        if (totalSize == 0L) {
            uploadEmptyFile(directoryUrl, fileName)
            onProgress(1L, 1L)
            return
        }
        val chunkSize = up2kChunkSize(totalSize)
        val hashes = computeChunkHashes(file, chunkSize)
        val initPayload = buildHandshakeBody(fileName, totalSize, lastModifiedSeconds, hashes)
        val initResponse = sendHandshake(directoryUrl, initPayload)
        if (initResponse.missingHashes.isEmpty()) {
            onProgress(totalSize, totalSize)
            return
        }

        val chunkIndexByHash = buildMap {
            hashes.forEachIndexed { index, hash ->
                if (!containsKey(hash)) put(hash, index)
            }
        }
        val alreadyUploadedChunks = hashes.size - initResponse.missingHashes.size
        var uploadedBytes = minOf(alreadyUploadedChunks.toLong() * chunkSize, totalSize)
        onProgress(uploadedBytes, totalSize)

        RandomAccessFile(file, "r").use { raf ->
            for (chunkHash in initResponse.missingHashes) {
                val chunkIndex = chunkIndexByHash[chunkHash]
                    ?: throw IllegalStateException("Server requested unknown chunk hash")
                val offset = chunkIndex.toLong() * chunkSize
                val length = minOf(chunkSize, totalSize - offset).toInt()
                val bytes = readChunk(raf, offset, length)
                sendChunk(directoryUrl, initResponse.wark, chunkHash, bytes)
                uploadedBytes = minOf(uploadedBytes + length, totalSize)
                onProgress(uploadedBytes, totalSize)
            }
        }

        val finalizeResponse = sendHandshake(directoryUrl, initPayload)
        if (finalizeResponse.missingHashes.isNotEmpty()) {
            throw IllegalStateException(
                "Upload incomplete: ${finalizeResponse.missingHashes.size} chunks still missing"
            )
        }
        onProgress(totalSize, totalSize)
    }

    private fun uploadEmptyFile(directoryUrl: String, fileName: String) {
        val url = directoryUrl.trimEnd('/') + "/" + CopypartyPathEncoder.encodeFullPath("", fileName, false).trimStart('/')
        val request = Request.Builder()
            .url(url)
            .put(ByteArray(0).toRequestBody(OCTET_STREAM))
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Empty file upload failed (${response.code})")
            }
        }
    }

    private fun sendHandshake(directoryUrl: String, jsonBody: String): Up2kHandshakeResponseData {
        val request = Request.Builder()
            .url(directoryUrl)
            .post(jsonBody.toRequestBody(TEXT_PLAIN_UTF8))
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("up2k handshake failed (${response.code}): $raw")
            }
            return handshakeAdapter.fromJson(raw)
                ?: throw IllegalStateException("Invalid up2k handshake response")
        }
    }

    private fun sendChunk(
        directoryUrl: String,
        wark: String,
        chunkHash: String,
        bytes: ByteArray,
    ) {
        val request = Request.Builder()
            .url(directoryUrl)
            .header("X-Up2k-Hash", chunkHash)
            .header("X-Up2k-Wark", wark)
            .post(bytes.toRequestBody(OCTET_STREAM))
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val body = response.body?.string().orEmpty()
                throw IllegalStateException("up2k chunk upload failed (${response.code}): $body")
            }
        }
    }

    private fun readChunk(raf: RandomAccessFile, offset: Long, length: Int): ByteArray {
        val buffer = ByteArray(length)
        raf.seek(offset)
        raf.readFully(buffer)
        return buffer
    }

    private fun buildHandshakeBody(
        fileName: String,
        size: Long,
        lastModifiedSeconds: Long,
        hashes: List<String>,
    ): String = mapAdapter.toJson(
        mapOf(
            "name" to fileName,
            "size" to size,
            "lmod" to lastModifiedSeconds,
            "hash" to hashes,
        )
    )

    internal fun computeChunkHashes(file: File, chunkSize: Long): List<String> {
        val hashes = mutableListOf<String>()
        val ioBuffer = ByteArray(HASH_BUFFER_SIZE)
        file.inputStream().use { input ->
            var remainingInFile = file.length()
            while (remainingInFile > 0L) {
                val digest = MessageDigest.getInstance("SHA-512")
                var remainingInChunk = minOf(chunkSize, remainingInFile)
                while (remainingInChunk > 0L) {
                    val toRead = minOf(ioBuffer.size.toLong(), remainingInChunk).toInt()
                    val read = input.read(ioBuffer, 0, toRead)
                    if (read <= 0) break
                    digest.update(ioBuffer, 0, read)
                    remainingInChunk -= read
                    remainingInFile -= read
                }
                hashes += encodeUp2kDigest(digest.digest())
            }
        }
        return hashes
    }

    companion object {
        private const val HASH_BUFFER_SIZE = 64 * 1024
        private val TEXT_PLAIN_UTF8 = "text/plain; charset=utf-8".toMediaType()
        private val OCTET_STREAM = "application/octet-stream".toMediaType()

        internal fun up2kChunkSize(fileSize: Long): Long {
            var chunkSize = 1024L * 1024L
            var stepSize = 512L * 1024L
            while (true) {
                for (mul in intArrayOf(1, 2)) {
                    val chunks = if (fileSize <= 0L) 1L else (fileSize + chunkSize - 1L) / chunkSize
                    if (chunks <= 256L || (chunkSize >= 32L * 1024L * 1024L && chunks <= 4096L)) {
                        return chunkSize
                    }
                    chunkSize += stepSize
                    stepSize *= mul
                }
            }
        }

        internal fun encodeUp2kDigest(sha512Bytes: ByteArray): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(sha512Bytes.copyOf(33))
    }
}
