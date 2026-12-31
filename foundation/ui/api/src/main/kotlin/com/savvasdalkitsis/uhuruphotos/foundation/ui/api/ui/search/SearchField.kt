/*
Copyright 2024 Savvas Dalkitsis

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

package com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.window.LocalWindowSize
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.jetbrains.compose.resources.stringResource
import uhuruphotos_android.foundation.strings.api.generated.resources.Res.string
import uhuruphotos_android.foundation.strings.api.generated.resources.clear
import uhuruphotos_android.foundation.strings.api.generated.resources.search_for_something
import uhuruphotos_android.foundation.strings.api.generated.resources.search_icon

@Composable
fun SharedTransitionScope.SearchField(
    queryCacheKey: String,
    latestQuery: String,
    enabled: Boolean = true,
    showSearchIcon: Boolean = true,
    placeholder: String? = null,
    searchSuggestions: ImmutableList<SearchSuggestion> = persistentListOf(),
    suggestionLeadingContent: ImmutableMap<String, @Composable SharedTransitionScope.(SearchSuggestion) -> Unit> = persistentMapOf(),
    suggestionTrailingContent: ImmutableMap<String, @Composable (SearchSuggestion) -> Unit> = persistentMapOf(),
    autoFocus: Boolean = false,
    onDisabledClick: () -> Unit = {},
    onNewQuery: (String) -> Unit,
    onSearchForSuggestion: (SearchSuggestion) -> Unit = {},
    onSearchFor: (String) -> Unit,
) {
    var query by remember(queryCacheKey) { mutableStateOf(latestQuery) }
    var isFocused by remember { mutableStateOf(false) }
    var suggestionsDismissed by remember(queryCacheKey) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    fun changeQuery(newQuery: String) {
        query = newQuery
        suggestionsDismissed = false
        onNewQuery(newQuery)
    }

    fun submitQuery() {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            suggestionsDismissed = true
            focusManager.clearFocus()
            onSearchFor(trimmed)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        val fieldModifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .focusRequester(focusRequester)
            .onFocusChanged { focusState ->
                isFocused = focusState.hasFocus
                if (focusState.hasFocus) {
                    suggestionsDismissed = false
                }
            }
            .let { base -> if (enabled) base else base.clickable { onDisabledClick() } }

        TextField(
            modifier = fieldModifier,
            enabled = enabled,
            maxLines = 1,
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            trailingIcon = {
                SearchFieldTrailingIcons(
                    enabled = enabled,
                    showClearButton = enabled && query.isNotEmpty(),
                    showSearchIcon = showSearchIcon,
                    onClear = { changeQuery("") },
                    onSearch = ::submitQuery,
                )
            },
            keyboardOptions = KeyboardOptions.Default.copy(
                autoCorrectEnabled = true,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(onSearch = { submitQuery() }),
            placeholder = { Text(placeholder ?: stringResource(string.search_for_something)) },
            value = query,
            onValueChange = ::changeQuery,
        )

        LaunchedEffect(autoFocus) {
            if (autoFocus) {
                focusRequester.requestFocus()
            }
        }

        val heightShort = LocalWindowSize.current.heightSizeClass == WindowHeightSizeClass.Compact
        val showSuggestions = !heightShort && enabled && isFocused && !suggestionsDismissed && searchSuggestions.isNotEmpty()
        if (showSuggestions) {
            Spacer(modifier = Modifier.height(6.dp))
            SearchSuggestions(
                suggestions = searchSuggestions,
                leadingContent = suggestionLeadingContent,
                trailingContent = suggestionTrailingContent,
            ) { suggestion ->
                changeQuery(suggestion.filterable)
                suggestionsDismissed = true
                focusManager.clearFocus()
                onSearchForSuggestion(suggestion)
            }
        }
    }
}

@Composable
private fun SearchFieldTrailingIcons(
    enabled: Boolean,
    showClearButton: Boolean,
    showSearchIcon: Boolean,
    onClear: () -> Unit,
    onSearch: () -> Unit,
) {
    Row {
        AnimatedVisibility(
            visible = showClearButton,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            IconButton(
                enabled = enabled,
                onClick = onClear,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(string.clear),
                )
            }
        }

        if (showSearchIcon) {
            IconButton(
                enabled = enabled,
                onClick = onSearch,
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(string.search_icon),
                )
            }
        }
    }
}
