/*
Copyright 2022 Savvas Dalkitsis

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

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.ServerUseCase
import com.savvasdalkitsis.uhuruphotos.foundation.http.api.prefixedWithHttpsIfNeeded
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.PlainTextPreferences
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.Preferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

const val DEFAULT_PUBLIC_SERVER_URL = "https://librephotos-2917.0x7sec.com"

private const val KEY_LOCAL = "localServerUrl"
private const val KEY_PUBLIC = "publicServerUrl"
private const val KEY_LEGACY = "serverUrl"
private const val KEY_ACTIVE = "activeServerUrl"

class ServerUseCase @Inject constructor(
    @PlainTextPreferences
    private val preferences: Preferences,
) : ServerUseCase {

    override fun observeMaybeServerUrl(): Flow<String?> =
        combine(
            preferences.observeNullableString(KEY_ACTIVE, defaultValue = ""),
            observePublicServerUrl(),
        ) { active, public -> active?.trim()?.ifBlank { null } ?: public }
            .distinctUntilChanged()

    override fun observeServerUrl(): Flow<String> = observeMaybeServerUrl().map { it.orEmpty() }

    override fun getServerUrl(): String? = trimmed(KEY_ACTIVE) ?: publicUrl()

    override suspend fun setServerUrl(serverUrl: String) {
        setActiveServerUrl(serverUrl)
    }

    override fun observeLocalServerUrl(): Flow<String?> =
        preferences.observeNullableString(KEY_LOCAL, defaultValue = "")
            .map { it?.trim()?.ifBlank { null } }
            .distinctUntilChanged()

    override fun observePublicServerUrl(): Flow<String?> =
        combine(
            preferences.observeNullableString(KEY_PUBLIC, defaultValue = ""),
            preferences.observeNullableString(KEY_LEGACY, defaultValue = ""),
        ) { public, legacy -> resolvePublicUrl(public, legacy) }
            .distinctUntilChanged()

    override fun getLocalServerUrl(): String? = trimmed(KEY_LOCAL)

    override fun getPublicServerUrl(): String? = publicUrl()

    override fun getActiveServerUrl(): String? = trimmed(KEY_ACTIVE)

    override fun observeActiveServerUrl(): Flow<String> = observeServerUrl()

    override suspend fun setLocalServerUrl(serverUrl: String) {
        preferences.setString(KEY_LOCAL, normalize(serverUrl))
    }

    override suspend fun setPublicServerUrl(serverUrl: String) {
        preferences.setString(KEY_PUBLIC, normalize(serverUrl))
    }

    override suspend fun setActiveServerUrl(serverUrl: String?) {
        val normalized = serverUrl?.trim()?.ifBlank { null }?.let(::normalize)
        if (normalized == null) preferences.remove(KEY_ACTIVE) else preferences.setString(KEY_ACTIVE, normalized)
    }

    override suspend fun revertToPublicServerUrl() {
        preferences.remove(KEY_ACTIVE)
    }

    private fun resolvePublicUrl(public: String?, legacy: String?): String =
        normalize(public?.trim()?.ifBlank { null } ?: legacy?.trim()?.ifBlank { null } ?: DEFAULT_PUBLIC_SERVER_URL)

    private fun publicUrl(): String? =
        trimmed(KEY_PUBLIC)?.let(::normalize)
            ?: trimmed(KEY_LEGACY)?.let(::normalize)
            ?: DEFAULT_PUBLIC_SERVER_URL

    private fun trimmed(key: String): String? =
        preferences.getNullableString(key, null)?.trim()?.ifBlank { null }

    private fun normalize(url: String): String = url.prefixedWithHttpsIfNeeded.removeSuffix("/")
}
