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
package com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.usecase

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.ServerSelectionState
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.Credentials
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerAutoSelectorUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.discovery.LocalNetworkScanner
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.discovery.LocalServerDiscovery
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.discovery.LocalServerVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ServerAutoSelector @Inject constructor(
    private val serverUseCase: ServerUseCase,
    private val discovery: LocalServerDiscovery,
    private val localServerVerifier: LocalServerVerifier,
) : ServerAutoSelectorUseCase {

    private val stateFlow = MutableStateFlow<ServerSelectionState>(ServerSelectionState.Idle)

    override fun observeState(): Flow<ServerSelectionState> = stateFlow

    override suspend fun reselect(credentials: Credentials?): ServerSelectionState {
        stateFlow.value = ServerSelectionState.Scanning
        val discovered = withContext(Dispatchers.IO) {
            runCatching {
                discovery.discover(
                    subnets = LocalNetworkScanner.subnets(),
                    savedUrls = listOfNotNull(serverUseCase.getLocalServerUrl()),
                    onProgress = {},
                )
            }.getOrNull()
        }
        val next = when {
            discovered == null -> ServerSelectionState.Public("no local server found")
            credentials == null || credentials.isEmpty -> ServerSelectionState.Public("no saved credentials")
            verify(discovered, credentials) -> ServerSelectionState.Local(discovered)
            else -> ServerSelectionState.Public("local server rejected the saved credentials")
        }
        if (next is ServerSelectionState.Local) {
            serverUseCase.setLocalServerUrl(next.url)
            serverUseCase.setActiveServerUrl(next.url)
        } else {
            serverUseCase.revertToPublicServerUrl()
        }
        stateFlow.value = next
        return next
    }

    override suspend fun onNetworkLost(): ServerSelectionState {
        serverUseCase.revertToPublicServerUrl()
        val next = ServerSelectionState.Public("network lost")
        stateFlow.value = next
        return next
    }

    override fun isLocalActive(): Boolean {
        val active = serverUseCase.getActiveServerUrl() ?: return false
        val local = serverUseCase.getLocalServerUrl() ?: return false
        return active == local
    }

    private suspend fun verify(url: String, credentials: Credentials): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { localServerVerifier.canAuthenticate(url, credentials) }.getOrDefault(false)
        }
}
