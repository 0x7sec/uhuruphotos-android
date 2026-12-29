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
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.discovery.LocalServerDiscovery
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.discovery.LocalServerVerifier
import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.discovery.ScanProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ServerAutoSelectorTest {

    private val local = "http://192.168.1.5:8000"
    private val public = "https://librephotos-2917.0x7sec.com"
    private val credentials = Credentials("user", "pass")

    @Test
    fun `selects local when discovered and saved credentials verify`() = runTest {
        val verified = mutableListOf<String>()
        val serverUseCase = fakeServerUseCase()

        val state = selector(serverUseCase, discovered = local, verifier = { url, _ ->
            verified += url
            true
        }).reselect(credentials)

        assertEquals(ServerSelectionState.Local(local), state)
        assertEquals(local, serverUseCase.getServerUrl())
        assertEquals(local, serverUseCase.getLocalServerUrl())
        assertEquals(listOf(local), verified)
    }

    @Test
    fun `selects public when the local server rejects the saved credentials`() = runTest {
        val serverUseCase = fakeServerUseCase()

        val state = selector(serverUseCase, discovered = local, verifier = { _, _ -> false }).reselect(credentials)

        assertEquals(public, serverUseCase.getServerUrl())
        assertTrue(state is ServerSelectionState.Public)
    }

    @Test
    fun `selects public when no local server is found`() = runTest {
        val verified = mutableListOf<String>()
        val serverUseCase = fakeServerUseCase()

        selector(serverUseCase, discovered = null, verifier = { url, _ ->
            verified += url
            true
        }).reselect(credentials)

        assertEquals(public, serverUseCase.getServerUrl())
        assertTrue(verified.isEmpty())
    }

    @Test
    fun `selects public when there are no saved credentials to verify`() = runTest {
        val serverUseCase = fakeServerUseCase()

        selector(serverUseCase, discovered = local, verifier = { _, _ -> true }).reselect(null)

        assertEquals(public, serverUseCase.getServerUrl())
    }

    @Test
    fun `keeps public when the local candidate cannot be probed`() = runTest {
        val serverUseCase = fakeServerUseCase()

        selector(serverUseCase, discovered = local, verifier = { _, _ ->
            throw IOException("connection refused")
        }).reselect(credentials)

        assertEquals(public, serverUseCase.getServerUrl())
    }

    @Test
    fun `reverts to public on network loss`() = runTest {
        val serverUseCase = fakeServerUseCase()
        serverUseCase.setActiveServerUrl(local)

        selector(serverUseCase, discovered = local, verifier = { _, _ -> true }).onNetworkLost()

        assertEquals(public, serverUseCase.getServerUrl())
    }

    @Test
    fun `reports whether local is the active server`() = runTest {
        val serverUseCase = fakeServerUseCase()
        serverUseCase.setLocalServerUrl(local)
        val selector = selector(serverUseCase, discovered = local, verifier = { _, _ -> true })

        serverUseCase.setActiveServerUrl(local)
        assertTrue(selector.isLocalActive())
        serverUseCase.setActiveServerUrl(public)
        assertFalse(selector.isLocalActive())
    }

    private fun selector(
        serverUseCase: ServerUseCase,
        discovered: String?,
        verifier: (String, Credentials) -> Boolean,
    ) = ServerAutoSelector(
        serverUseCase = serverUseCase,
        discovery = object : LocalServerDiscovery {
            override suspend fun discover(
                subnets: List<String>,
                savedUrls: List<String>,
                onProgress: (ScanProgress) -> Unit,
            ) = discovered
        },
        localServerVerifier = object : LocalServerVerifier {
            override suspend fun canAuthenticate(serverUrl: String, credentials: Credentials): Boolean =
                verifier(serverUrl, credentials)
        },
    )

    private fun fakeServerUseCase() = FakeServerUseCase().apply {
        publicUrl = public
        activeUrl = public
    }

    private inner class FakeServerUseCase : ServerUseCase {
        var localUrl: String? = null
        var publicUrl: String = public
        var activeUrl: String = public

        override fun observeServerUrl(): Flow<String> = MutableStateFlow(activeUrl)
        override fun observeMaybeServerUrl(): Flow<String?> = MutableStateFlow(activeUrl)
        override fun getServerUrl(): String = activeUrl
        override suspend fun setServerUrl(serverUrl: String) {
            activeUrl = serverUrl
        }

        override fun observeLocalServerUrl(): Flow<String?> = MutableStateFlow(localUrl)
        override fun observePublicServerUrl(): Flow<String?> = MutableStateFlow(publicUrl)
        override fun getLocalServerUrl(): String? = localUrl
        override fun getPublicServerUrl(): String = publicUrl
        override fun getActiveServerUrl(): String? = activeUrl
        override fun observeActiveServerUrl(): Flow<String> = MutableStateFlow(activeUrl)
        override suspend fun setLocalServerUrl(serverUrl: String) {
            localUrl = serverUrl
        }

        override suspend fun setPublicServerUrl(serverUrl: String) {
            publicUrl = serverUrl
        }

        override suspend fun setActiveServerUrl(serverUrl: String?) {
            activeUrl = serverUrl ?: publicUrl
        }

        override suspend fun revertToPublicServerUrl() {
            activeUrl = publicUrl
        }
    }
}
