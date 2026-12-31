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
package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui

import android.webkit.MimeTypeMap
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.FilesStateMapper
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object FileDetailsFormatter {

    fun formatType(
        isDirectory: Boolean,
        extension: String,
        folderLabel: String,
        fileLabel: String,
        mimeLookup: (String) -> String? = { ext ->
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        },
    ): String {
        if (isDirectory) return folderLabel
        val cleanExt = extension.trim().lowercase(Locale.US)
        if (cleanExt.isEmpty()) return fileLabel
        val upperExt = cleanExt.uppercase(Locale.US)
        val mime = mimeLookup(cleanExt)?.takeIf { it.isNotBlank() }
        return if (mime != null) "$upperExt ($mime)" else upperExt
    }

    fun formatDetailedSize(sizeBytes: Long): Pair<String, String?> {
        val compact = FilesStateMapper.formatSize(sizeBytes)
        val exact = if (sizeBytes >= 1024L) {
            NumberFormat.getIntegerInstance(Locale.US).format(sizeBytes)
        } else {
            null
        }
        return compact to exact
    }

    fun formatLocation(relativePath: String, rootLabel: String): String {
        val clean = relativePath.trim('/')
        val parent = clean.substringBeforeLast('/', missingDelimiterValue = "")
        if (parent.isEmpty()) return rootLabel
        return "$rootLabel / ${parent.split('/').filter { it.isNotEmpty() }.joinToString(" / ")}"
    }

    fun formatPath(relativePath: String): String {
        val clean = relativePath.trim('/')
        return if (clean.isEmpty()) "/" else "/$clean"
    }

    fun formatModified(epochSeconds: Long): String {
        if (epochSeconds <= 0L) return ""
        return SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.US).format(Date(epochSeconds * 1000L))
    }
}
