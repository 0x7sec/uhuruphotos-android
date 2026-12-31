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
package com.savvasdalkitsis.uhuruphotos.foundation.upload.implementation.usecase

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedMediaInput
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.math.BigInteger
import java.security.MessageDigest
import javax.inject.Inject

class SharedMediaStager @Inject constructor(
    private val contentResolver: ContentResolver,
) {
    fun stage(
        input: SharedMediaInput,
        stagingDir: File,
        id: Long,
    ): StagedMedia = stageFromStream(
        input = input,
        stagingDir = stagingDir,
        id = id,
        openStream = {
            contentResolver.openInputStream(Uri.parse(input.uri))
                ?: throw IllegalStateException("Could not open shared media URI")
        },
    )

    internal fun stageFromStream(
        input: SharedMediaInput,
        stagingDir: File,
        id: Long,
        openStream: () -> InputStream,
    ): StagedMedia {
        val displayName = resolveFilename(input.displayName, input.mimeType, id)
        val stagedFile = File(stagingDir, "${kotlin.math.abs(id)}_$displayName")
        return try {
            val (size, md5) = copyAndHash(openStream, stagedFile)
            if (size <= 0L) {
                stagedFile.delete()
                throw IllegalArgumentException("Shared media file is empty")
            }
            StagedMedia(
                displayName = displayName,
                filePath = stagedFile.absolutePath,
                size = size,
                md5 = md5,
            )
        } catch (t: Throwable) {
            stagedFile.delete()
            throw t
        }
    }

    private fun copyAndHash(
        openStream: () -> InputStream,
        destination: File,
    ): Pair<Long, String> {
        val digest = MessageDigest.getInstance("MD5")
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        openStream().use { input ->
            FileOutputStream(destination).use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    total += read
                }
                output.flush()
            }
        }
        val md5 = BigInteger(1, digest.digest()).toString(16).padStart(32, '0')
        return total to md5
    }

    internal fun resolveFilename(rawName: String, mimeType: String, id: Long): String {
        val cleaned = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(INVALID_FILENAME_CHARS, "_")
            .trim()
            .trimStart('.')
        val base = cleaned.ifEmpty { defaultBaseName(mimeType, id) }
        if (hasExtension(base)) return base
        val ext = extensionForMimeType(mimeType)
        return if (ext != null) "$base.$ext" else base
    }

    private fun defaultBaseName(mimeType: String, id: Long): String {
        val prefix = if (mimeType.startsWith("video/")) "VID" else "IMG"
        return "${prefix}_${kotlin.math.abs(id)}"
    }

    private fun hasExtension(name: String): Boolean {
        val dot = name.lastIndexOf('.')
        return dot in 1 until name.length - 1
    }

    private fun extensionForMimeType(mimeType: String): String? {
        val normalized = mimeType.lowercase().substringBefore(';').trim()
        return FALLBACK_EXTENSIONS[normalized]
            ?: runCatching { MimeTypeMap.getSingleton()?.getExtensionFromMimeType(normalized) }.getOrNull()
    }

    data class StagedMedia(
        val displayName: String,
        val filePath: String,
        val size: Long,
        val md5: String,
    )

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
        val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\u0000]""")
        val FALLBACK_EXTENSIONS = mapOf(
            "image/jpeg" to "jpg",
            "image/jpg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp",
            "image/gif" to "gif",
            "image/heic" to "heic",
            "image/heif" to "heif",
            "image/avif" to "avif",
            "image/bmp" to "bmp",
            "video/mp4" to "mp4",
            "video/quicktime" to "mov",
            "video/x-matroska" to "mkv",
            "video/webm" to "webm",
            "video/3gpp" to "3gp",
        )
    }
}
