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
package com.savvasdalkitsis.uhuruphotos.app.share

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.IntentCompat
import java.util.Locale
import javax.inject.Inject

class SharedIntentParser @Inject constructor() {

    fun parse(intent: Intent?, contentResolver: ContentResolver): ParsedSharedMedia {
        if (intent == null) return ParsedSharedMedia(emptyList(), 0)
        val uris = extractUris(intent)
        if (uris.isEmpty()) return ParsedSharedMedia(emptyList(), 0)
        val items = uris.mapIndexed { index, uri ->
            val metadata = queryMetadata(uri, contentResolver)
            val mimeType = resolveMimeType(uri, metadata.displayName, intent.type, contentResolver)
            val isMedia = isMediaMimeType(mimeType)
            SharedPreviewItem(
                uri = uri.toString(),
                displayName = metadata.displayName?.takeIf { it.isNotBlank() }
                    ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
                    ?: defaultDisplayName(mimeType, index + 1),
                mimeType = mimeType,
                sizeBytes = metadata.sizeBytes,
                isVideo = mimeType.startsWith("video/"),
                isMedia = isMedia,
            )
        }
        return ParsedSharedMedia(items = items, skippedCount = 0)
    }

    internal fun extractUris(intent: Intent): List<Uri> {
        val result = LinkedHashSet<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(result::add)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.forEach(result::add)
            }
            else -> return emptyList()
        }
        val clipData = intent.clipData
        if (clipData != null) {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i).uri?.let(result::add)
            }
        }
        return result.toList()
    }

    private fun queryMetadata(uri: Uri, contentResolver: ContentResolver): UriMetadata =
        runCatching {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use UriMetadata(null, 0L)
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = nameIndex.takeIf { it >= 0 }?.let { cursor.getString(it) }
                val size = sizeIndex.takeIf { it >= 0 }?.takeUnless { cursor.isNull(it) }
                    ?.let { cursor.getLong(it) } ?: 0L
                UriMetadata(name, maxOf(size, 0L))
            } ?: UriMetadata(null, 0L)
        }.getOrDefault(UriMetadata(null, 0L))

    private fun resolveMimeType(
        uri: Uri,
        displayName: String?,
        intentType: String?,
        contentResolver: ContentResolver,
    ): String {
        val fromResolver = runCatching { contentResolver.getType(uri) }.getOrNull()
            ?.lowercase(Locale.US)
            ?.substringBefore(';')
            ?.trim()
        if (fromResolver != null && fromResolver != "*/*" && fromResolver != "application/octet-stream") {
            return fromResolver
        }
        val extension = extensionFrom(displayName) ?: extensionFrom(uri.lastPathSegment)
        val fromExtension = extension?.let(::mimeTypeForExtension)
        if (fromExtension != null) return fromExtension
        val normalizedIntent = intentType?.lowercase(Locale.US)?.substringBefore(';')?.trim()
        if (!normalizedIntent.isNullOrBlank() && normalizedIntent != "*/*" && !normalizedIntent.endsWith("/*")) {
            return normalizedIntent
        }
        if (normalizedIntent == "image/*" || normalizedIntent == "video/*") {
            return normalizedIntent
        }
        return fromResolver ?: "application/octet-stream"
    }

    private fun extensionFrom(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val dot = name.lastIndexOf('.')
        return if (dot in 1 until name.length - 1) name.substring(dot + 1).lowercase(Locale.US) else null
    }

    private fun mimeTypeForExtension(ext: String): String? =
        EXTENSION_MIME_TYPES[ext]
            ?: runCatching { MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext) }.getOrNull()

    private fun isMediaMimeType(mimeType: String): Boolean =
        mimeType.startsWith("image/") || mimeType.startsWith("video/")

    private fun defaultDisplayName(mimeType: String, index: Int): String = when {
        mimeType.startsWith("video/") -> "video_$index"
        mimeType.startsWith("image/") -> "photo_$index"
        else -> "file_$index"
    }

    private data class UriMetadata(
        val displayName: String?,
        val sizeBytes: Long,
    )

    companion object {
        fun formatByteSize(bytes: Long): String {
            if (bytes <= 0L) return ""
            val units = arrayOf("B", "KB", "MB", "GB")
            var value = bytes.toDouble()
            var unitIndex = 0
            while (value >= 1024.0 && unitIndex < units.lastIndex) {
                value /= 1024.0
                unitIndex++
            }
            return if (unitIndex == 0) {
                "$bytes B"
            } else {
                String.format(Locale.US, "%.1f %s", value, units[unitIndex])
            }
        }

        private val EXTENSION_MIME_TYPES = mapOf(
            "jpg" to "image/jpeg",
            "jpeg" to "image/jpeg",
            "png" to "image/png",
            "webp" to "image/webp",
            "gif" to "image/gif",
            "heic" to "image/heic",
            "heif" to "image/heif",
            "avif" to "image/avif",
            "bmp" to "image/bmp",
            "dng" to "image/x-adobe-dng",
            "mp4" to "video/mp4",
            "mov" to "video/quicktime",
            "mkv" to "video/x-matroska",
            "webm" to "video/webm",
            "3gp" to "video/3gpp",
        )
    }
}

data class ParsedSharedMedia(
    val items: List<SharedPreviewItem>,
    val skippedCount: Int,
)
