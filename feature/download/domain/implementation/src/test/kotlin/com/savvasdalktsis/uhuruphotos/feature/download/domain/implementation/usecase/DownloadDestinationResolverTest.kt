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
package com.savvasdalktsis.uhuruphotos.feature.download.domain.implementation.usecase

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadDestinationResolverTest {

    @Test
    fun `extracts clean file name from Windows backslash path into Restored folder`() {
        val result = DownloadDestinationResolver.resolve(
            remotePath = """D:\PHV_Backup\mukhlasg7\web\hq934an1_page-0001.jpg""",
            fallbackId = "hash1",
            isVideo = false,
        )

        assertEquals(
            DownloadDestination(
                title = "hq934an1_page-0001.jpg",
                subPath = "Restored/hq934an1_page-0001.jpg",
                mimeType = "image/jpeg",
            ),
            result,
        )
    }

    @Test
    fun `handles mixed separators, illegal characters, and extensionless files`() {
        val mixed = DownloadDestinationResolver.resolve(
            remotePath = """D:\PHV_Backup/sub\photo:1*2?.PNG""",
            fallbackId = "hash2",
            isVideo = false,
        )
        assertEquals("photo_1_2_.png", mixed.title)
        assertEquals("Restored/photo_1_2_.png", mixed.subPath)
        assertEquals("image/png", mixed.mimeType)

        val noExt = DownloadDestinationResolver.resolve(
            remotePath = """D:\PHV_Backup\IMG_1234""",
            fallbackId = "hash3",
            isVideo = false,
        )
        assertEquals("IMG_1234.jpg", noExt.title)
        assertEquals("Restored/IMG_1234.jpg", noExt.subPath)
        assertEquals("image/jpeg", noExt.mimeType)
    }

    @Test
    fun `falls back to media id and video defaults when path is null or invalid`() {
        val missing = DownloadDestinationResolver.resolve(
            remotePath = null,
            fallbackId = "vid_42",
            isVideo = true,
        )
        assertEquals("vid_42.mp4", missing.title)
        assertEquals("Restored/vid_42.mp4", missing.subPath)
        assertEquals("video/mp4", missing.mimeType)

        val dotsOnly = DownloadDestinationResolver.resolve(
            remotePath = """D:\folder\...""",
            fallbackId = "img_7",
            isVideo = false,
        )
        assertEquals("img_7.jpg", dotsOnly.title)
        assertEquals("Restored/img_7.jpg", dotsOnly.subPath)
    }
}
