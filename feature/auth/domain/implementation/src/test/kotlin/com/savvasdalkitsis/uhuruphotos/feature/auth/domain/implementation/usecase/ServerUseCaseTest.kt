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

import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.Preferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerUseCaseTest {

    private val preferences = FakePreferences()
    private val underTest = ServerUseCase(preferences)

    @Test
    fun `public url defaults to the configured server`() {
        assertEquals("https://librephotos-2917.0x7sec.com", underTest.getPublicServerUrl())
    }

    @Test
    fun `normalizes local and public urls`() = runTest {
        underTest.setLocalServerUrl("http://192.168.1.5:8000/")
        underTest.setPublicServerUrl("photos.example.com/")

        assertEquals("http://192.168.1.5:8000", underTest.getLocalServerUrl())
        assertEquals("https://photos.example.com", underTest.getPublicServerUrl())
    }

    @Test
    fun `migrates a legacy server url into the public url`() {
        preferences.values["serverUrl"] = "https://old.example.com"

        assertEquals("https://old.example.com", underTest.getPublicServerUrl())
    }

    @Test
    fun `falls back to the public url when no active url is set`() {
        assertEquals("https://librephotos-2917.0x7sec.com", underTest.getServerUrl())
    }

    @Test
    fun `falls back to the public url once the active local url is cleared`() = runTest {
        underTest.setActiveServerUrl("http://192.168.1.5:8000")

        underTest.revertToPublicServerUrl()

        assertEquals("https://librephotos-2917.0x7sec.com", underTest.getServerUrl())
    }

    @Test
    fun `falls back to the legacy url when the public url is cleared`() = runTest {
        preferences.values["serverUrl"] = "https://old.example.com"
        underTest.setPublicServerUrl("")

        assertEquals("https://old.example.com", underTest.getServerUrl())
    }

    @Test
    fun `observes the active url as it changes`() = runTest {
        val flow = underTest.observeServerUrl()

        underTest.setActiveServerUrl("http://192.168.1.5:8000")

        assertEquals("http://192.168.1.5:8000", flow.first())
    }

    @Test
    fun `observes the public url when no active url is stored`() = runTest {
        assertEquals("https://librephotos-2917.0x7sec.com", underTest.observeServerUrl().first())
    }

    @Test
    fun `observes the legacy url when the public url is cleared`() = runTest {
        preferences.values["serverUrl"] = "https://old.example.com"
        underTest.setPublicServerUrl("")

        assertEquals("https://old.example.com", underTest.observeServerUrl().first())
    }
}

private class FakePreferences(
    val values: MutableMap<String, String> = mutableMapOf(),
) : Preferences {
    private val flows = mutableMapOf<String, MutableStateFlow<String?>>()

    private fun flow(key: String) = flows.getOrPut(key) { MutableStateFlow(values[key]) }

    override fun remove(key: String) {
        values.remove(key)
        flows.remove(key)
    }

    override fun contains(key: String): Boolean = key in values
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
    override fun observeBoolean(key: String, defaultValue: Boolean): Flow<Boolean> = MutableStateFlow(defaultValue)
    override fun setBoolean(key: String, value: Boolean) = Unit
    override fun getInt(key: String, defaultValue: Int): Int = defaultValue
    override fun getNullableInt(key: String, defaultValue: Int?): Int? = defaultValue
    override fun observeInt(key: String, defaultValue: Int): Flow<Int> = MutableStateFlow(defaultValue)
    override fun setInt(key: String, value: Int) = Unit
    override fun getDouble(key: String, defaultValue: Double): Double = defaultValue
    override fun getNullableDouble(key: String, defaultValue: Double?): Double? = defaultValue
    override fun observeDouble(key: String, defaultValue: Double): Flow<Double> = MutableStateFlow(defaultValue)
    override fun setDouble(key: String, value: Double) = Unit
    override fun getFloat(key: String, defaultValue: Float): Float = defaultValue
    override fun getNullableFloat(key: String, defaultValue: Float?): Float? = defaultValue
    override fun observeFloat(key: String, defaultValue: Float): Flow<Float> = MutableStateFlow(defaultValue)
    override fun setFloat(key: String, value: Float) = Unit
    override fun getString(key: String, defaultValue: String): String = values[key] ?: defaultValue
    override fun getNullableString(key: String, defaultValue: String?): String? = values[key] ?: defaultValue

    override fun observeString(key: String, defaultValue: String): Flow<String> =
        kotlinx.coroutines.flow.flow { flow(key).collect { emit(it ?: defaultValue) } }

    override fun observeNullableString(key: String, defaultValue: String?): Flow<String?> =
        kotlinx.coroutines.flow.flow { flow(key).collect { emit(it ?: defaultValue) } }

    override fun setString(key: String, value: String) {
        values[key] = value
        flow(key).value = value
    }

    override fun getStringSet(key: String, defaultValue: Set<String>): Set<String> = defaultValue
    override fun observeStringSet(key: String, defaultValue: Set<String>): Flow<Set<String>> = MutableStateFlow(defaultValue)
    override fun setStringSet(key: String, value: Set<String>) = Unit
    override fun <T : Enum<T>> getEnum(key: String, defaultValue: T, factory: (String) -> T): T = defaultValue
    override fun <T : Enum<T>> getEnumNullable(key: String, defaultValue: T?, factory: (String) -> T): T? = defaultValue
    override fun <T : Enum<T>> observeEnum(key: String, defaultValue: T, factory: (String) -> T): Flow<T> = MutableStateFlow(defaultValue)
    override fun <T : Enum<T>> observeEnumNullable(key: String, defaultValue: T?, factory: (String) -> T): Flow<T?> = MutableStateFlow(defaultValue)
    override fun <T : Enum<T>> setEnum(key: String, value: T, factory: (String) -> T) = Unit
}
