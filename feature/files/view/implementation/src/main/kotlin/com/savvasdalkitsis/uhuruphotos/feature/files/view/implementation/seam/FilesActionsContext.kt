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
package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileSortOrder
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.usecase.FilesUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import dagger.hilt.android.qualifiers.ApplicationContext
import usecase.ToasterUseCase
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

class FilesActionsContext @Inject constructor(
    val filesUseCase: FilesUseCase,
    val toaster: ToasterUseCase,
    val navigator: Navigator,
    @ApplicationContext private val context: Context,
) {
    @Volatile internal var activeUserRoot: String = ""
    @Volatile internal var activePath: String = ""
    @Volatile internal var activeSortOrder: FileSortOrder = FileSortOrder.NAME_ASC
    @Volatile internal var activeSearching: Boolean = false
    @Volatile internal var lastSearchedQuery: String = ""
    internal val searchSequence = AtomicLong(0L)
    fun openFileExternally(file: File, extension: String): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share.fileprovider", file)
        val mime = mimeTypeFor(extension)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    fun shareFileExternally(file: File, extension: String): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share.fileprovider", file)
        val mime = mimeTypeFor(extension)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    fun openUrlInBrowser(url: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun mimeTypeFor(extension: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase())
            ?: "*/*"
}
