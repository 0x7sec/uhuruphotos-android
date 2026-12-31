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

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesStatusModel
import com.squareup.moshi.Moshi
import io.mockk.every
import io.mockk.mockk
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CopypartyApiClientTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val moshi = Moshi.Builder().build()
    private val serverUseCase: ServerUseCase = mockk {
        every { getActiveServerUrl() } returns "http://192.168.1.5:8000"
        every { getServerUrl() } returns "http://192.168.1.5:8000"
    }

    private fun clientWith(handler: (Request) -> Pair<Int, String>): CopypartyApiClient {
        val okHttp = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val (code, body) = handler(req)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        return CopypartyApiClient(okHttp, serverUseCase, moshi, Up2kUploader(okHttp, moshi))
    }

    @Test
    fun `maps files status codes cleanly`() {
        val available = clientWith {
            200 to """{"enabled":true,"username":"mukhlasg7","base_path":"/files","user_root":"/files/u/mukhlasg7"}"""
        }.checkStatus()
        assertEquals(
            FilesStatusModel.Available("mukhlasg7", "/files", "/files/u/mukhlasg7"),
            available,
        )
        assertEquals(FilesStatusModel.Unauthenticated, clientWith { 401 to "" }.checkStatus())
        assertEquals(FilesStatusModel.Unavailable, clientWith { 404 to "" }.checkStatus())
        assertEquals(FilesStatusModel.Offline, clientWith { 503 to "" }.checkStatus())
    }

    @Test
    fun `lists directories and files with thumbnails, search, mkdir, rename, delete, and download`() {
        val recorded = mutableListOf<Triple<String, String, String?>>()
        val api = clientWith { req ->
            recorded += Triple(req.method, req.url.encodedPath + (req.url.encodedQuery?.let { "?$it" } ?: ""), req.header("Destination"))
            when {
                req.url.encodedQuery == "ls&j" -> 200 to """
                    {
                      "dirs":[{"href":"Docs/","sz":100,"ext":"---","ts":1700000000,"tags":{".files":3}}],
                      "files":[
                        {"href":"pic.jpg?k=a1","sz":2048,"ext":"jpg","ts":1700000100,"tags":{}},
                        {"href":"note.pdf?k=b2","sz":512,"ext":"pdf","ts":1700000200,"tags":{}}
                      ],
                      "srvinf":"UhuruPhotos Files</span> // <span>500 GiB free",
                      "perms":["read","write","move","delete"]
                    }
                """.trimIndent()
                req.url.encodedQuery == "srch" -> 200 to """
                    {"hits":[{"rp":"/files/u/mukhlasg7/Docs/note.pdf","sz":512,"ts":1700000200,"ext":"pdf"}]}
                """.trimIndent()
                req.method == "GET" && req.url.encodedPath.endsWith("note.pdf") -> 200 to "pdf-bytes"
                else -> 201 to "ok"
            }
        }

        val dir = api.listDirectory("/files/u/mukhlasg7", "")
        assertEquals(3, dir.entries.size)
        assertTrue(dir.entries[0].isDirectory)
        assertEquals(3, dir.entries[0].itemCount)
        assertEquals("http://192.168.1.5:8000/files/u/mukhlasg7/pic.jpg?th=w", dir.entries[1].thumbnailUrl)
        assertNull(dir.entries[2].thumbnailUrl)
        assertEquals("UhuruPhotos Files // 500 GiB free", dir.storageSummary)

        val hits = api.search("/files/u/mukhlasg7", "note")
        assertEquals(1, hits.size)
        assertEquals("Docs/note.pdf", hits.first().relativePath)

        api.createFolder("/files/u/mukhlasg7", "", "Archive")
        api.rename("/files/u/mukhlasg7", dir.entries[2], "renamed.pdf")
        api.delete("/files/u/mukhlasg7", dir.entries[0])

        val dest = tempFolder.newFile("dl.pdf")
        api.downloadToFile(dir.entries[2].downloadPath, dest)
        assertEquals("pdf-bytes", dest.readText())
        assertTrue(recorded.any { it.first == "MOVE" && it.third == "/files/u/mukhlasg7/renamed.pdf" })
        assertTrue(recorded.any { it.first == "DELETE" && it.second == "/files/u/mukhlasg7/Docs/" })
    }

    @Test
    fun `search sends Copyparty like DSL and normalizes unprefixed hit paths`() {
        var sentBody = ""
        val api = clientWith { req ->
            val buf = Buffer()
            req.body?.writeTo(buf)
            sentBody = buf.readUtf8()
            200 to """
                {"hits":[{"rp":"files/u/mukhlasg7/Docs/Abo%20Jaan.mp3?k=Y6jG","sz":1024,"ts":1700000200,"ext":"mp3"}]}
            """.trimIndent()
        }

        val hits = api.search("/files/u/mukhlasg7", "Abo Jaan")

        assertTrue(
            "Expected Copyparty DSL in body, got: $sentBody",
            sentBody.contains("""(name like \"*Abo*\" or path like \"*Abo*\") and (name like \"*Jaan*\" or path like \"*Jaan*\")"""),
        )
        assertEquals(1, hits.size)
        assertEquals("Abo Jaan.mp3", hits.first().name)
        assertEquals("Docs/Abo Jaan.mp3", hits.first().relativePath)
        assertEquals("/files/u/mukhlasg7/Docs/Abo%20Jaan.mp3", hits.first().downloadPath)
    }
}
