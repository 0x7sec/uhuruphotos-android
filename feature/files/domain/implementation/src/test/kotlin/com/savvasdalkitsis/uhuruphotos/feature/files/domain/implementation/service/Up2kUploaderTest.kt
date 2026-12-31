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

import com.squareup.moshi.Moshi
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Up2kUploaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val moshi = Moshi.Builder().build()

    @Test
    fun `matches copyparty up2k chunk size curve and 33-byte sha512 hash`() {
        assertEquals(1024L * 1024L, Up2kUploader.up2kChunkSize(10L))
        assertEquals(1024L * 1024L, Up2kUploader.up2kChunkSize(256L * 1024 * 1024))
        assertEquals(1536L * 1024L, Up2kUploader.up2kChunkSize(257L * 1024 * 1024))
        assertEquals(32L * 1024 * 1024, Up2kUploader.up2kChunkSize(64L * 1024 * 1024 * 1024))

        val file = tempFolder.newFile("probe.txt").apply {
            writeBytes("hello up2k chunked world!".toByteArray())
        }
        val uploader = Up2kUploader(OkHttpClient(), moshi)
        val hashes = uploader.computeChunkHashes(file, 1024L * 1024L)

        assertEquals(listOf("W_p5KTjSBZDBmrMD3MVvjnJlEXXfD9g75xJRiZdZQSZS"), hashes)
    }

    @Test
    fun `uploads only missing chunks and finalizes via up2k handshake`() = runTest {
        val file = tempFolder.newFile("data.bin").apply {
            writeBytes("hello up2k chunked world!".toByteArray())
        }
        val expectedHash = "W_p5KTjSBZDBmrMD3MVvjnJlEXXfD9g75xJRiZdZQSZS"
        val receivedChunkHashes = mutableListOf<String>()
        var handshakeCalls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val chunkHash = req.header("X-Up2k-Hash")
            val body = if (chunkHash != null) {
                receivedChunkHashes += chunkHash
                "thank"
            } else {
                handshakeCalls++
                if (handshakeCalls == 1) {
                    """{"wark":"w1","hash":["$expectedHash"]}"""
                } else {
                    """{"wark":"w1","hash":[]}"""
                }
            }
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

        val progress = mutableListOf<Pair<Long, Long>>()
        Up2kUploader(client, moshi).upload(
            directoryUrl = "http://127.0.0.1:8000/files/u/mukhlasg7/",
            file = file,
            fileName = "data.bin",
            lastModifiedSeconds = 1700000000L,
        ) { uploaded, total -> progress += uploaded to total }

        assertEquals(listOf(expectedHash), receivedChunkHashes)
        assertEquals(2, handshakeCalls)
        assertEquals(file.length() to file.length(), progress.last())
    }

    @Test
    fun `skips chunk uploads immediately when server deduplicates file`() = runTest {
        val file = tempFolder.newFile("dup.bin").apply { writeBytes("duplicate".toByteArray()) }
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"wark":"w2","hash":[]}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

        Up2kUploader(client, moshi).upload(
            directoryUrl = "http://127.0.0.1:8000/files/u/mukhlasg7/",
            file = file,
            fileName = "dup.bin",
            lastModifiedSeconds = 1700000000L,
        ) { _, _ -> }

        assertEquals(1, calls)
    }
}
