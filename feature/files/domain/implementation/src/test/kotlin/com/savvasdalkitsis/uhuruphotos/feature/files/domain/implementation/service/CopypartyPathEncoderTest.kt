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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CopypartyPathEncoderTest {

    @Test
    fun `normalizes, joins, and encodes path segments safely`() {
        assertEquals("docs/2026", CopypartyPathEncoder.normalizeRelativePath("/docs/../2026/./"))
        assertEquals("docs/report.pdf", CopypartyPathEncoder.joinRelative("docs", "report.pdf"))
        assertEquals("docs", CopypartyPathEncoder.parentOf("docs/report.pdf"))
        assertEquals("", CopypartyPathEncoder.parentOf("report.pdf"))
        assertEquals(
            "/files/u/mukhlasg7/My%20Docs/a%20b.pdf",
            CopypartyPathEncoder.encodeFullPath("/files/u/mukhlasg7", "My Docs/a b.pdf", trailingSlash = false),
        )
        assertEquals(
            "/files/u/mukhlasg7/My%20Docs/",
            CopypartyPathEncoder.encodeFullPath("/files/u/mukhlasg7", "My Docs", trailingSlash = true),
        )
    }

    @Test
    fun `decodes copyparty hrefs with file keys, strips html, and classifies thumbnails`() {
        assertEquals("sample+1 file.txt", CopypartyPathEncoder.decodeHrefName("sample+1%20file.txt?k=Z5vN"))
        assertEquals("_probe_dir", CopypartyPathEncoder.decodeHrefName("_probe_dir/"))
        assertEquals("a_b_c", CopypartyPathEncoder.sanitizeSingleName("..a/b:c"))
        assertEquals(
            "UhuruPhotos Files // 554 GiB free",
            CopypartyPathEncoder.stripHtml("UhuruPhotos Files</span> // <span>554 GiB free"),
        )
        assertNull(CopypartyPathEncoder.stripHtml("<span>   </span>"))
        assertTrue(CopypartyPathEncoder.supportsThumbnail("HEIC"))
        assertTrue(CopypartyPathEncoder.supportsThumbnail("mp4"))
        assertFalse(CopypartyPathEncoder.supportsThumbnail("pdf"))
    }

    @Test
    fun `returns empty search DSL for blank or wildcard-only queries`() {
        assertEquals("", CopypartyPathEncoder.buildSearchQuery(""))
        assertEquals("", CopypartyPathEncoder.buildSearchQuery("   "))
        assertEquals("", CopypartyPathEncoder.buildSearchQuery("*** \"\""))
    }
}
