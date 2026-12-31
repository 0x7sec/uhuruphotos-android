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
package com.savvasdalkitsis.uhuruphotos.feature.catalogue.auto.domain.implementation.service.http.response

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AutoAlbumSummaryResponseTest {

    private val adapter = Moshi.Builder().build().adapter(AutoAlbumsResponseData::class.java)

    @Test
    fun `tolerates nullable photos, title, timestamp, and favorited fields in auto album list`() {
        val parsed = adapter.fromJson(
            """{
                "results": [
                    {"id": 1, "title": null, "timestamp": null, "photos": null, "photo_count": 0, "favorited": null},
                    {"id": 2, "title": "Weekend Trip", "timestamp": "2026-05-01T10:00:00Z", "photos": {"image_hash": "abc123", "video": true}, "photo_count": 4, "favorited": true}
                ]
            }"""
        )!!

        val dbModels = parsed.results.map { it.toAutoAlbums() }

        assertEquals(2, dbModels.size)
        assertEquals("", dbModels[0].coverPhotoHash)
        assertFalse(dbModels[0].isFavorite == true)
        assertEquals("abc123", dbModels[1].coverPhotoHash)
        assertEquals(true, dbModels[1].coverPhotoIsVideo)
    }
}
