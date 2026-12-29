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
package com.savvasdalkitsis.uhuruphotos.feature.auth.domain.implementation.discovery

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLibrePhotosDiscoveryTest {

    @Test
    fun `finds the host that answers the librephotos setup endpoint`() = runTest {
        val progress = mutableListOf<ScanProgress>()

        val discovered = LocalServerSearcher.search(
            savedUrls = emptyList(),
            targets = listOf("http://192.168.1.4:8000", "http://192.168.1.5:8000"),
            probe = { url -> url.takeIf { it == "http://192.168.1.5:8000" } },
            onProgress = { progress += it },
        )

        assertEquals("http://192.168.1.5:8000", discovered)
        assertTrue(progress.last().isFound)
        assertTrue(progress.last().isFinished)
    }

    @Test
    fun `prefers the saved local url when it still hosts a librephotos server`() = runTest {
        val discovered = LocalServerSearcher.search(
            savedUrls = listOf("http://nas.local:8001"),
            targets = listOf("http://192.168.1.5:8000"),
            probe = { url -> url.takeIf { it.startsWith("http://nas.local") } },
            onProgress = {},
        )

        assertEquals("http://nas.local:8001", discovered)
    }

    @Test
    fun `returns nothing when the scanned network has no librephotos server`() = runTest {
        val progress = mutableListOf<ScanProgress>()

        val discovered = LocalServerSearcher.search(
            savedUrls = emptyList(),
            targets = listOf("http://192.168.1.5:8000", "http://192.168.1.6:8000"),
            probe = { null },
            onProgress = { progress += it },
        )

        assertNull(discovered)
        assertTrue(progress.last().isFinished)
        assertFalse(progress.last().isFound)
    }

    @Test
    fun `allows an empty subnet list and reports it as finished without findings`() = runTest {
        val progress = mutableListOf<ScanProgress>()

        val discovered = LocalLibrePhotosDiscovery.withProbe { "http://found" }
            .discover(subnets = emptyList(), savedUrls = emptyList()) { progress += it }

        assertNull(discovered)
        assertEquals(listOf(ScanProgress(0, 0, isFound = false, isFinished = true)), progress)
    }

    @Test
    fun `only scans private 24-bit subnets and skips the subnet and broadcast addresses`() {
        val targets = LocalNetworkScanner.targetsFor(
            listOf("192.168.1.10/24", "127.0.0.1/24", "169.254.3.4/24", "10.0.0.5/24", "172.16.0.1/24")
        )

        assertTrue(targets.count { it.hostAddress.orEmpty().startsWith("192.168.1.") } in 250..254)
        assertTrue(targets.count { it.hostAddress.orEmpty().startsWith("10.0.0.") } in 250..254)
        assertEquals(0, targets.count { it.hostAddress.orEmpty().startsWith("127.") })
    }

    @Test
    fun `answers librephotos only for a setup response carrying the librephotos fields`() {
        assertTrue(isLibrePhotosResponse("""{"isFirstTimeSetup":false,"installation":"windows_installed"}"""))
        assertFalse(isLibrePhotosResponse("""{"isFirstTimeSetup":false}"""))
        assertFalse(isLibrePhotosResponse("<html>router login</html>"))
    }

    @Test
    fun `builds the default setup endpoint on port 8000`() {
        assertEquals("http://192.168.1.5:8000/api/firsttimesetup/", LocalNetworkScanner.setupEndpoint("192.168.1.5"))
        assertEquals("http://192.168.1.5:8000", LocalNetworkScanner.serverUrl("192.168.1.5"))
        assertEquals(8000, DEFAULT_LOCAL_PORT)
    }
}
