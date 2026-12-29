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

import kotlinx.coroutines.Dispatchers
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

interface LocalServerDiscovery {
    suspend fun discover(
        subnets: List<String>,
        savedUrls: List<String>,
        onProgress: (ScanProgress) -> Unit,
    ): String?
}

data class ScanProgress(
    val scanned: Int,
    val total: Int,
    val isFound: Boolean,
    val isFinished: Boolean,
)

const val DEFAULT_LOCAL_PORT = 8000
private const val MAX_THREADS = 64
private const val SETUP_PATH = "/api/firsttimesetup/"

object LibrePhotosProbe {
    fun probe(url: String): String? =
        url.takeIf { HttpProbeClient.get("${url.removeSuffix("/")}$SETUP_PATH")?.let(::isLibrePhotosResponse) == true }
}

object LocalServerSearcher {
    fun search(
        savedUrls: List<String>,
        targets: List<String>,
        probe: (String) -> String?,
        onProgress: (ScanProgress) -> Unit,
    ): String? {
        savedUrls.firstNotNullOfOrNull(probe)
            ?.let { onProgress(ScanProgress(1, 1, isFound = true, isFinished = true)); return it }
        if (targets.isEmpty()) {
            onProgress(ScanProgress(0, 0, isFound = false, isFinished = true))
            return null
        }
        val executor = Executors.newFixedThreadPool(minOf(MAX_THREADS, targets.size))
        val progress = AtomicInteger()
        val found = AtomicReference<String?>(null)
        return try {
            targets.forEach { target ->
                executor.execute {
                    probe(target)?.let { found.compareAndSet(null, it) }
                    progress.incrementAndGet()
                }
            }
            executor.shutdown()
            while (!executor.awaitTermination(100, TimeUnit.MILLISECONDS)) {
                onProgress(ScanProgress(progress.get(), targets.size, found.get() != null, false))
            }
            val result = found.get()
            onProgress(ScanProgress(targets.size, targets.size, result != null, true))
            result
        } finally {
            executor.shutdownNow()
        }
    }
}

class LocalLibrePhotosDiscovery private constructor(
    private val probe: (String) -> String?,
) : LocalServerDiscovery {
    @Inject constructor() : this(LibrePhotosProbe::probe)

    companion object {
        fun withProbe(probe: (String) -> String?): LocalServerDiscovery = LocalLibrePhotosDiscovery(probe)
    }
    override suspend fun discover(
        subnets: List<String>,
        savedUrls: List<String>,
        onProgress: (ScanProgress) -> Unit,
    ): String? = LocalServerSearcher.search(
        savedUrls = savedUrls,
        targets = LocalNetworkScanner.targetsFor(subnets).map { LocalNetworkScanner.serverUrl(it.hostAddress) },
        probe = probe,
        onProgress = onProgress,
    )
}

object LocalNetworkScanner {
    val scanDispatcher = Dispatchers.IO

    fun targetsFor(subnets: List<String>): List<InetAddress> =
        subnets.flatMap(::addressesOf).distinctBy { it.hostAddress }

    fun setupEndpoint(host: String): String = "http://$host:$DEFAULT_LOCAL_PORT$SETUP_PATH"

    fun serverUrl(host: String): String = "http://$host:$DEFAULT_LOCAL_PORT"

    fun subnets(): List<String> =
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filter { it.isSiteLocalAddress }
                .map { "${it.hostAddress}/24" }
                .distinct()
        }.getOrDefault(emptyList())

    private fun addressesOf(subnet: String): List<InetAddress> {
        val host = InetAddress.getByName(subnet.substringBefore('/')) as? Inet4Address ?: return emptyList()
        val bytes = host.address
        if (bytes.size != 4 || !host.isSiteLocalAddress) return emptyList()
        val network = bytes.copyOf().also { it[3] = 0 }
        return (1..254).filter { it != bytes[3].toInt() && it != 255 }.map { last ->
            network.copyOf().also { it[3] = last.toByte() }.let(InetAddress::getByAddress)
        }
    }
}

fun isLibrePhotosResponse(body: String): Boolean =
    body.contains("\"isFirstTimeSetup\"") && body.contains("\"installation\"")
