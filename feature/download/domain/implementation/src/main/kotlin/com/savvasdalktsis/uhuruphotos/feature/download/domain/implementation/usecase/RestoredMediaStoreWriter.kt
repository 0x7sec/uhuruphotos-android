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

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

internal data class SavedRestoredMedia(
    val mediaStoreId: Long?,
    val localPath: String,
)

internal fun interface RestoredMediaWriter {
    fun save(
        inputStream: InputStream,
        destination: DownloadDestination,
        isVideo: Boolean,
    ): SavedRestoredMedia
}

@Singleton
internal class RestoredMediaStoreWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) : RestoredMediaWriter {

    override fun save(
        inputStream: InputStream,
        destination: DownloadDestination,
        isVideo: Boolean,
    ): SavedRestoredMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        saveToMediaStore(context.contentResolver, inputStream, destination, isVideo)
    } else {
        saveToLegacyPublicDir(inputStream, destination)
    }

    internal fun saveToMediaStore(
        resolver: ContentResolver,
        inputStream: InputStream,
        destination: DownloadDestination,
        isVideo: Boolean,
    ): SavedRestoredMedia {
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val relativePath = "${Environment.DIRECTORY_DCIM}/${DownloadDestinationResolver.RESTORED_FOLDER}"
        val insertValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, destination.title)
            put(MediaStore.MediaColumns.MIME_TYPE, destination.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, insertValues)
            ?: throw IOException("Could not create MediaStore entry for ${destination.title}")
        try {
            val bytesWritten = resolver.openOutputStream(uri)?.use { out ->
                inputStream.copyTo(out)
            } ?: throw IOException("Could not open output stream for $uri")
            if (bytesWritten <= 0L) {
                throw IOException("Downloaded file was empty: ${destination.title}")
            }
            val finalizeValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, finalizeValues, null, null)
            val mediaStoreId = runCatching { ContentUris.parseId(uri) }.getOrNull()?.takeIf { it >= 0L }
            val localPath = queryLocalPath(resolver, uri, destination.title)
            return SavedRestoredMedia(mediaStoreId = mediaStoreId, localPath = localPath)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    internal fun saveToLegacyPublicDir(
        inputStream: InputStream,
        destination: DownloadDestination,
        baseDir: File = legacyRestoredDir(),
    ): SavedRestoredMedia {
        baseDir.mkdirs()
        val target = uniqueFile(baseDir, destination.title)
        try {
            val bytesWritten = FileOutputStream(target).use { out ->
                inputStream.copyTo(out)
            }
            if (bytesWritten <= 0L) {
                throw IOException("Downloaded file was empty: ${destination.title}")
            }
            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(target.absolutePath),
                    arrayOf(destination.mimeType),
                    null,
                )
            }
            return SavedRestoredMedia(mediaStoreId = null, localPath = target.absolutePath)
        } catch (t: Throwable) {
            target.delete()
            throw t
        }
    }

    private fun queryLocalPath(
        resolver: ContentResolver,
        uri: Uri,
        fallbackFileName: String,
    ): String {
        val queried = runCatching {
            resolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val data = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                if (!data.isNullOrBlank()) return@use data
                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                displayName?.takeIf { it.isNotBlank() }?.let { File(legacyRestoredDir(), it).absolutePath }
            }
        }.getOrNull()
        return queried ?: File(legacyRestoredDir(), fallbackFileName).absolutePath
    }

    @Suppress("DEPRECATION")
    private fun legacyRestoredDir(): File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
        DownloadDestinationResolver.RESTORED_FOLDER,
    )

    private fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var suffix = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$suffix$ext")
            suffix++
        }
        return candidate
    }
}
