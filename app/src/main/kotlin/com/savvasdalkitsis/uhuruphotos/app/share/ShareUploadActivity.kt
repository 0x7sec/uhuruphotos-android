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

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.fragment.app.FragmentActivity
import com.savvasdalkitsis.uhuruphotos.app.AppActivity
import com.savvasdalkitsis.uhuruphotos.app.navigation.CompositionLocalProviders
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import org.jetbrains.compose.resources.getPluralString
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.plurals
import uhuruphotos_android.foundation.strings.api.generated.resources.uploading_x_items_to_uhuruphotos
import javax.inject.Inject

@AndroidEntryPoint
class ShareUploadActivity : FragmentActivity() {

    @Inject lateinit var compositionLocalProviders: CompositionLocalProviders

    private val viewModel: ShareUploadViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.initialize(intent, contentResolver)
        setContent {
            val state by viewModel.state.collectAsState()
            val folderPickerCallbacks = remember(viewModel) {
                ShareFolderPickerCallbacks(
                    onOpen = viewModel::openFolderPicker,
                    onBrowse = viewModel::browseFolder,
                    onNavigateUp = viewModel::navigateFolderUp,
                    onShowCreateFolder = viewModel::showCreateFolder,
                    onCreateFolder = viewModel::createFolder,
                    onConfirm = viewModel::confirmSelectedFolder,
                    onClose = viewModel::closeFolderPicker,
                )
            }
            LaunchedEffect(Unit) {
                viewModel.events.collect(::handleEvent)
            }
            BackHandler {
                if (state.folderPicker.isOpen) {
                    viewModel.navigateFolderUp()
                } else {
                    viewModel.cancel()
                }
            }
            compositionLocalProviders.Provide {
                AppTheme {
                    ShareUploadSheet(
                        state = state,
                        onUpload = viewModel::startUpload,
                        onRemoveItem = viewModel::removeItem,
                        onRetry = viewModel::retry,
                        onOpenApp = ::openMainApp,
                        onDismiss = viewModel::cancel,
                        folderPickerCallbacks = folderPickerCallbacks,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleNewIntent(intent, contentResolver)
    }

    private suspend fun handleEvent(event: ShareUploadEvent) {
        when (event) {
            is ShareUploadEvent.Queued -> {
                val message = getPluralString(
                    plurals.uploading_x_items_to_uhuruphotos,
                    event.queuedCount,
                    event.queuedCount,
                )
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                finish()
            }
            ShareUploadEvent.Dismiss -> finish()
        }
    }

    private fun openMainApp() {
        startActivity(
            Intent(this, AppActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        )
        finish()
    }
}
