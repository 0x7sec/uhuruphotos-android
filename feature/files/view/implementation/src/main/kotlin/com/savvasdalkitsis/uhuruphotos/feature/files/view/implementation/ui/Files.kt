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
@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.account.view.api.ui.AccountOverviewActionBar
import com.savvasdalkitsis.uhuruphotos.feature.account.view.api.ui.AccountOverviewContent
import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.PredefinedCollageDisplayState
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileSortOrder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ChangeSortOrder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.FilesAction
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.NavigateUp
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenInBrowser
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.Refresh
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleFabMenu
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleSearch
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleViewMode
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.UpdateSearchQuery
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.UploadUris
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesAvailabilityState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.viewmodel.FilesCompositeAction
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.viewmodel.FilesCompositeState
import com.savvasdalkitsis.uhuruphotos.feature.home.view.api.ui.HomeScaffold
import com.savvasdalkitsis.uhuruphotos.foundation.seam.api.Either
import com.savvasdalkitsis.uhuruphotos.foundation.sharedelement.api.blurIf
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.Logo
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.refresh.SwipeRefresh
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.close
import uhuruphotos_android.foundation.strings.api.generated.resources.files
import uhuruphotos_android.foundation.strings.api.generated.resources.grid_view
import uhuruphotos_android.foundation.strings.api.generated.resources.list_view
import uhuruphotos_android.foundation.strings.api.generated.resources.more_options
import uhuruphotos_android.foundation.strings.api.generated.resources.open_in_browser
import uhuruphotos_android.foundation.strings.api.generated.resources.search
import uhuruphotos_android.foundation.strings.api.generated.resources.search_files
import uhuruphotos_android.foundation.strings.api.generated.resources.sort_date
import uhuruphotos_android.foundation.strings.api.generated.resources.sort_name
import uhuruphotos_android.foundation.strings.api.generated.resources.sort_size
import uhuruphotos_android.foundation.strings.api.generated.resources.upload_files

@Composable
internal fun SharedTransitionScope.Files(
    state: FilesCompositeState,
    actions: (FilesCompositeAction) -> Unit,
) {
    FilesScreen(
        state = state.first,
        isShowingPopUp = state.second.showAccountOverview,
        action = { actions(Either.Left(it)) },
        actionBarContent = {
            AccountOverviewActionBar(state.second) {
                actions(Either.Right(it))
            }
        },
        additionalContent = {
            AccountOverviewContent(state.second) {
                actions(Either.Right(it))
            }
        },
    )
}

@Composable
internal fun FilesScreen(
    state: FilesState,
    isShowingPopUp: Boolean = false,
    action: (FilesAction) -> Unit,
    actionBarContent: @Composable () -> Unit = {},
    additionalContent: @Composable () -> Unit = {},
) {
    BackHandler(enabled = state.searchActive || state.currentPath.isNotEmpty()) {
        action(NavigateUp)
    }
    ResetSearchOnExit(state.searchActive, action)
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            action(UploadUris(uris.map { it.toString() }))
        }
    }
    HomeScaffold(
        modifier = Modifier.blurIf(isShowingPopUp),
        title = { FilesTopBarTitle(state, action) },
        homeFeedDisplay = PredefinedCollageDisplayState.default,
        showLibrary = true,
        onReselected = {
            if (state.currentPath.isNotEmpty() || state.searchActive) {
                action(OpenFolder(""))
            }
        },
        actionBarContent = {
            FilesTopBarActions(state, action)
            actionBarContent()
        },
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            SwipeRefresh(
                indicatorPadding = contentPadding,
                isRefreshing = state.isRefreshing,
                onRefresh = { action(Refresh) },
            ) {
                FilesBody(contentPadding, state, action)
            }
            if (state.isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = contentPadding.calculateTopPadding())
                        .align(Alignment.TopCenter),
                )
            }
            if (state.availability == FilesAvailabilityState.AVAILABLE && state.canWrite) {
                FloatingActionButton(
                    onClick = { action(ToggleFabMenu(true)) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 16.dp,
                            bottom = contentPadding.calculateBottomPadding() + 16.dp,
                        ),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(string.upload_files))
                }
            }
        }
        additionalContent()
    }
    FilesDialogs(
        state = state,
        onPickFiles = {
            action(ToggleFabMenu(false))
            filePicker.launch(arrayOf("*/*"))
        },
        action = action,
    )
}

@Composable
private fun ResetSearchOnExit(searchActive: Boolean, action: (FilesAction) -> Unit) {
    val latestSearchActive by rememberUpdatedState(searchActive)
    val latestAction by rememberUpdatedState(action)
    DisposableEffect(Unit) {
        onDispose { if (latestSearchActive) latestAction(ToggleSearch(false)) }
    }
}

@Composable
private fun FilesTopBarTitle(state: FilesState, action: (FilesAction) -> Unit) {
    if (state.searchActive) {
        var query by remember { mutableStateOf(state.searchQuery) }
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        TextField(
            value = query,
            onValueChange = { updated -> query = updated; action(UpdateSearchQuery(updated)) },
            placeholder = { Text(stringResource(string.search_files)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        )
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Logo()
            Text(stringResource(string.files))
        }
    }
}

@Composable
private fun FilesTopBarActions(
    state: FilesState,
    action: (FilesAction) -> Unit,
) {
    if (state.availability != FilesAvailabilityState.AVAILABLE) return
    if (state.searchActive) {
        IconButton(onClick = { action(ToggleSearch(false)) }) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(string.close))
        }
        return
    }
    IconButton(onClick = { action(ToggleSearch(true)) }) {
        Icon(Icons.Filled.Search, contentDescription = stringResource(string.search))
    }
    FilesOverflowMenu(state.isGridView, action)
}

@Composable
private fun FilesOverflowMenu(
    isGridView: Boolean,
    action: (FilesAction) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(string.more_options))
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(string.sort_name)) },
                onClick = { menuOpen = false; action(ChangeSortOrder(FileSortOrder.NAME_ASC)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(string.sort_date)) },
                onClick = { menuOpen = false; action(ChangeSortOrder(FileSortOrder.DATE_DESC)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(string.sort_size)) },
                onClick = { menuOpen = false; action(ChangeSortOrder(FileSortOrder.SIZE_DESC)) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (isGridView) string.list_view else string.grid_view)) },
                onClick = { menuOpen = false; action(ToggleViewMode) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(string.open_in_browser)) },
                onClick = { menuOpen = false; action(OpenInBrowser) },
            )
        }
    }
}
