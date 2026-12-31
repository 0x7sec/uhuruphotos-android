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
                req.url.encodedQuery == "ls&j" && req.url.encodedPath == "/files/u/mukhlasg7/" -> 200 to """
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
                req.url.encodedQuery == "ls&j" -> 200 to """{"dirs":[],"files":[],"perms":["read"]}"""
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
            if (req.url.encodedQuery == "srch") {
                val buf = Buffer()
                req.body?.writeTo(buf)
                sentBody = buf.readUtf8()
                200 to """
                    {"hits":[{"rp":"files/u/mukhlasg7/Docs/Abo%20Jaan.mp3?k=Y6jG","sz":1024,"ts":1700000200,"ext":"mp3"}]}
                """.trimIndent()
            } else {
                200 to """{"dirs":[],"files":[],"perms":["read"]}"""
            }
        }

        val hits = api.search("/files/u/mukhlasg7", "Abo Jaan")

        assertTrue(
            "Expected Copyparty DSL in body, got: $sentBody",
            sentBody.contains("""(name like \"*Abo*\" or path like \"*Abo*\") and (name like \"*Jaan*\" or path like \"*Jaan*\")"""),
        )
        assertTrue("Expected filename constraint in body, got: $sentBody", sentBody.contains("and (name like"))
        assertTrue("Expected a larger result window in body, got: $sentBody", sentBody.contains("\"n\":1000"))
        assertEquals(1, hits.size)
        assertEquals("Abo Jaan.mp3", hits.first().name)
        assertEquals("Docs/Abo Jaan.mp3", hits.first().relativePath)
        assertEquals("/files/u/mukhlasg7/Docs/Abo%20Jaan.mp3", hits.first().downloadPath)
    }

    @Test
    fun `search finds matching empty and nested folders and ignores userRoot prefix matches`() {
        val api = clientWith { req ->
            val path = req.url.encodedPath
            when {
                req.url.encodedQuery == "ls&j" && path == "/files/u/mukhlasg7/" -> 200 to """
                    {"dirs":[{"href":"test/","sz":0,"ext":"---","ts":1700000000,"tags":{".files":0}},{"href":"Work/","sz":0,"ext":"---","ts":1700000000,"tags":{".files":1}}],"files":[],"perms":["read"]}
                """.trimIndent()
                req.url.encodedQuery == "ls&j" && path == "/files/u/mukhlasg7/Work/" -> 200 to """
                    {"dirs":[{"href":"Invoices%202026/","sz":0,"ext":"---","ts":1700000000,"tags":{".files":2}}],"files":[],"perms":["read"]}
                """.trimIndent()
                req.url.encodedQuery == "ls&j" -> 200 to """{"dirs":[],"files":[],"perms":["read"]}"""
                req.url.encodedQuery == "srch" -> {
                    val buf = Buffer()
                    req.body?.writeTo(buf)
                    val q = buf.readUtf8()
                    if (q.contains("mukhlasg7")) {
                        200 to """{"hits":[{"rp":"files/u/mukhlasg7/note.txt","sz":10,"ts":1700000000,"ext":"txt"}]}"""
                    } else {
                        200 to """{"hits":[]}"""
                    }
                }
                else -> 404 to ""
            }
        }

        val testHits = api.search("/files/u/mukhlasg7", "test")
        assertEquals(1, testHits.size)
        assertTrue(testHits.first().isDirectory)
        assertEquals("test", testHits.first().name)
        assertEquals("test", testHits.first().relativePath)
        assertEquals("/files/u/mukhlasg7/test/", testHits.first().downloadPath)

        val nestedHits = api.search("/files/u/mukhlasg7", "work 2026")
        assertEquals(1, nestedHits.size)
        assertTrue(nestedHits.first().isDirectory)
        assertEquals("Invoices 2026", nestedHits.first().name)
        assertEquals("Work/Invoices 2026", nestedHits.first().relativePath)

        val rootPrefixHits = api.search("/files/u/mukhlasg7", "mukhlasg7")
        assertTrue(rootPrefixHits.isEmpty())
    }

    @Test
    fun `search derives matching ancestor folders from file hits when directory listing fails and invalidates cache`() {
        var failList = true
        var created = false
        val api = clientWith { req ->
            when {
                req.url.encodedQuery == "ls&j" && failList -> 500 to ""
                req.url.encodedQuery == "ls&j" && req.url.encodedPath == "/files/u/mukhlasg7/" -> 200 to (
                    if (created) """{"dirs":[{"href":"Archive/","sz":0,"ext":"---","ts":1,"tags":{}}],"files":[],"perms":["read","write"]}"""
                    else """{"dirs":[],"files":[],"perms":["read","write"]}"""
                )
                req.url.encodedQuery == "ls&j" -> 200 to """{"dirs":[],"files":[],"perms":["read"]}"""
                req.url.encodedQuery == "srch" -> 200 to """
                    {"hits":[{"rp":"files/u/mukhlasg7/Deep/Reports/q1.pdf","sz":10,"ts":1,"ext":"pdf"}]}
                """.trimIndent()
                else -> 201 to "ok"
            }
        }

        val ancestorHits = api.search("/files/u/mukhlasg7", "Reports")
        assertEquals(listOf("Deep/Reports"), ancestorHits.map { it.relativePath })
        assertTrue(ancestorHits.single().isDirectory)

        val scopedFileHits = api.search("/files/u/mukhlasg7", "Reports q1")
        assertEquals(listOf("Deep/Reports/q1.pdf"), scopedFileHits.map { it.relativePath })
        assertTrue(!scopedFileHits.single().isDirectory)

        failList = false
        assertTrue(api.search("/files/u/mukhlasg7", "Archive").isEmpty())
        created = true
        api.createFolder("/files/u/mukhlasg7", "", "Archive")
        assertTrue(api.search("/files/u/mukhlasg7", "Archive").any { it.isDirectory && it.name == "Archive" })
    }

    @Test
    fun `search for folder name excludes files inside it whose names do not match`() {
        val api = clientWith { req ->
            when {
                req.url.encodedQuery == "ls&j" && req.url.encodedPath == "/files/u/mukhlasg7/" -> 200 to """
                    {"dirs":[{"href":"test/","sz":0,"ext":"---","ts":1700000000,"tags":{".files":1}}],"files":[],"perms":["read"]}
                """.trimIndent()
                req.url.encodedQuery == "ls&j" -> 200 to """{"dirs":[],"files":[],"perms":["read"]}"""
                req.url.encodedQuery == "srch" -> 200 to """
                    {"hits":[{"rp":"files/u/mukhlasg7/test/ilovepdf_pages-to-jpg%20(2).zip","sz":100,"ts":1700000000,"ext":"zip"}]}
                """.trimIndent()
                else -> 404 to ""
            }
        }

        val folderOnly = api.search("/files/u/mukhlasg7", "test")
        assertEquals(1, folderOnly.size)
        assertTrue(folderOnly.single().isDirectory)
        assertEquals("test", folderOnly.single().name)

        val fileByName = api.search("/files/u/mukhlasg7", "ilove")
        assertEquals(1, fileByName.size)
        assertTrue(!fileByName.single().isDirectory)
        assertEquals("test/ilovepdf_pages-to-jpg (2).zip", fileByName.single().relativePath)
    }
}
