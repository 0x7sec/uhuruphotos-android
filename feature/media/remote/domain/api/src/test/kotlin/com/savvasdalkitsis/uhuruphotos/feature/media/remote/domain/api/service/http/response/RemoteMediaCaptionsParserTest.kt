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
package com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.service.http.response

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteMediaCaptionsParserTest {

    @Test
    fun `extracts trimmed user caption and ignores blank captions`() {
        assertEquals(
            "Graduation certificate",
            RemoteMediaCaptionsParser.extractUserCaption(mapOf("user_caption" to "  Graduation certificate  ")),
        )
        assertNull(RemoteMediaCaptionsParser.extractUserCaption(mapOf("user_caption" to "   ")))
        assertNull(RemoteMediaCaptionsParser.extractUserCaption(null))
    }

    @Test
    fun `extracts deduplicated things from tagging model tags and legacy places365`() {
        val openClip = mapOf(
            "openclip_vitb32" to mapOf("tags" to listOf("certificate", "Document", "certificate")),
        )
        assertEquals(listOf("certificate", "Document"), RemoteMediaCaptionsParser.extractThings(openClip))

        val legacy = mapOf(
            "places365" to mapOf(
                "categories" to listOf("beach", "ocean"),
                "attributes" to listOf("outdoor", "Beach"),
            ),
        )
        assertEquals(listOf("beach", "ocean", "outdoor"), RemoteMediaCaptionsParser.extractThings(legacy))
    }

    @Test
    fun `maps RemoteMediaItemResponseData to db model without leaking remote paths into things`() {
        val response = RemoteMediaItemResponseData(
            id = "photo-1",
            timestamp = "2026-12-31T13:36:18Z",
            captions = "certificate D:\\PHV_Backup\\user\\a.jpg D:\\PHV_Backup\\user\\a.jpg",
            captionsJson = mapOf(
                "user_caption" to "Official certificate",
                "openclip_vitb32" to mapOf("tags" to listOf("certificate")),
            ),
            location = null,
            thumbnailUrl = null,
            thumbnailHeight = null,
            thumbnailWidth = null,
            bigThumbnailUrl = null,
            smallThumbnailUrl = null,
            squareThumbnailUrl = null,
            bigSquareThumbnailUrl = null,
            smallSquareThumbnailUrl = null,
            tinySquareThumbnailUrl = null,
            imageHash = "hash123",
            imagePath = listOf("D:\\PHV_Backup\\user\\a.jpg"),
            video = false,
            rating = 0,
            people = null,
            size = 954_000L,
            height = 1755,
            width = 1240,
            focalLength = null,
            fStop = null,
            iso = null,
            shutterSpeed = null,
            lens = null,
            camera = null,
            focalLength35Equivalent = null,
            digitalZoomRatio = null,
            subjectDistance = null,
        )

        val db = response.toDbModel()

        assertEquals("Official certificate", db.userCaption)
        assertEquals(setOf("certificate"), db.things.deserializePaths)
    }
}
