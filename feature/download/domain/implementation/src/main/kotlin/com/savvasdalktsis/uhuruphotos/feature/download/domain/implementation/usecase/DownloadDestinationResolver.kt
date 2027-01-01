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

import android.webkit.MimeTypeMap
import java.util.Locale

internal data class DownloadDestination(
    val title: String,
    val subPath: String,
    val mimeType: String,
)

internal object DownloadDestinationResolver {

    const val RESTORED_FOLDER = "Restored"

    private val illegalCharsRegex = Regex("""[:\\/*?"<>|\u0000-\u001F]""")
    private val validExtensionRegex = Regex("""^[A-Za-z0-9]{1,8}$""")

    private val mimeTypesByExtension = mapOf(
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "bmp" to "image/bmp",
        "dng" to "image/x-adobe-dng",
        "mp4" to "video/mp4",
        "mov" to "video/quicktime",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "3gp" to "video/3gpp",
        "avi" to "video/x-msvideo",
    )

    fun resolve(
        remotePath: String?,
        fallbackId: String,
        isVideo: Boolean,
    ): DownloadDestination {
        val rawFileName = extractFileName(remotePath)
        val (baseName, extension) = splitNameAndExtension(rawFileName, fallbackId, isVideo)
        val finalFileName = "$baseName.$extension"
        return DownloadDestination(
            title = finalFileName,
            subPath = "$RESTORED_FOLDER/$finalFileName",
            mimeType = resolveMimeType(extension, isVideo),
        )
    }

    private fun extractFileName(remotePath: String?): String {
        val trimmed = remotePath?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val lastSeparator = maxOf(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'))
        return if (lastSeparator >= 0) trimmed.substring(lastSeparator + 1) else trimmed
    }

    private fun splitNameAndExtension(
        rawFileName: String,
        fallbackId: String,
        isVideo: Boolean,
    ): Pair<String, String> {
        val defaultExtension = if (isVideo) "mp4" else "jpg"
        val sanitizedFull = sanitizeSegment(rawFileName)
        val lastDot = sanitizedFull.lastIndexOf('.')
        val rawBase: String
        val extension: String
        if (lastDot > 0 && lastDot < sanitizedFull.lastIndex) {
            val candidateExt = sanitizedFull.substring(lastDot + 1).lowercase(Locale.US)
            if (validExtensionRegex.matches(candidateExt)) {
                rawBase = sanitizedFull.substring(0, lastDot)
                extension = candidateExt
            } else {
                rawBase = sanitizedFull
                extension = defaultExtension
            }
        } else {
            rawBase = sanitizedFull
            extension = defaultExtension
        }
        val cleanBase = sanitizeSegment(rawBase).ifBlank {
            sanitizeSegment(fallbackId).ifBlank { "media" }
        }
        return cleanBase to extension
    }

    private fun sanitizeSegment(segment: String): String =
        illegalCharsRegex.replace(segment.trim(), "_")
            .trim('.', ' ')

    private fun resolveMimeType(extension: String, isVideo: Boolean): String {
        val expectedPrefix = if (isVideo) "video/" else "image/"
        val known = mimeTypesByExtension[extension]
        if (known != null && known.startsWith(expectedPrefix)) return known
        val fromSystem = runCatching {
            MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(extension)
        }.getOrNull()
        if (fromSystem != null && fromSystem.startsWith(expectedPrefix)) return fromSystem
        return if (isVideo) "video/mp4" else "image/jpeg"
    }
}
