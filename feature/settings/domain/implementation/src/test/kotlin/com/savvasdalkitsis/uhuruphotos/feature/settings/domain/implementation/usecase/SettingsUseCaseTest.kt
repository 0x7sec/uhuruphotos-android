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
package com.savvasdalkitsis.uhuruphotos.feature.settings.domain.implementation.usecase

import androidx.work.NetworkType
import com.savvasdalkitsis.uhuruphotos.foundation.preferences.api.Preferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsUseCaseTest {

    private val preferences = MapPreferences()
    private val useCase = SettingsUseCase(preferences)

    @Test
    fun `changes the photo disk limit without changing the photo memory limit`() {
        useCase.setLightboxPhotoDiskCacheMaxLimit(1500)

        assertEquals(1500, useCase.getLightboxPhotoDiskCacheMaxLimit())
        assertEquals(200, useCase.getLightboxPhotoMemCacheMaxLimit())
    }

    @Test
    fun `changes the photo memory limit without changing the photo disk limit`() {
        useCase.setLightboxPhotoMemCacheMaxLimit(300)

        assertEquals(500, useCase.getLightboxPhotoDiskCacheMaxLimit())
        assertEquals(300, useCase.getLightboxPhotoMemCacheMaxLimit())
    }

    @Test
    fun `changes the thumbnail disk and memory limits independently`() {
        useCase.setThumbnailDiskCacheMaxLimit(900)
        useCase.setThumbnailMemCacheMaxLimit(120)

        assertEquals(900, useCase.getThumbnailDiskCacheMaxLimit())
        assertEquals(120, useCase.getThumbnailMemCacheMaxLimit())
    }

    @Test
    fun `keeps the legacy disk value and resets the shared memory value once`() = runTest {
        preferences.ints["imageDiskCacheSize"] = 1500
        preferences.ints["thumbnailDiskCacheSize"] = 900

        assertEquals(1500, useCase.getLightboxPhotoDiskCacheMaxLimit())
        assertEquals(200, useCase.getLightboxPhotoMemCacheMaxLimit())
        assertEquals(900, useCase.getThumbnailDiskCacheMaxLimit())
        assertEquals(200, useCase.getThumbnailMemCacheMaxLimit())
        assertEquals(1500, preferences.ints["imageDiskCacheSize"])
        assertEquals(900, preferences.ints["thumbnailDiskCacheSize"])

        assertEquals(1500, useCase.observeLightboxPhotoDiskCacheMaxLimit().first())
        assertEquals(200, useCase.observeLightboxPhotoMemCacheMaxLimit().first())
        assertEquals(900, useCase.observeThumbnailDiskCacheMaxLimit().first())
        assertEquals(200, useCase.observeThumbnailMemCacheMaxLimit().first())
    }

    @Test
    fun `keeps distinct values after migration across use case instances`() {
        preferences.ints["imageDiskCacheSize"] = 1500
        useCase.setLightboxPhotoMemCacheMaxLimit(250)

        val reloaded = SettingsUseCase(preferences)

        assertEquals(1500, reloaded.getLightboxPhotoDiskCacheMaxLimit())
        assertEquals(250, reloaded.getLightboxPhotoMemCacheMaxLimit())
    }
}

private class MapPreferences : Preferences {
    val ints = mutableMapOf<String, Int>()
    private val intFlows = mutableMapOf<String, MutableStateFlow<Int>>()

    override fun remove(key: String) {
        ints.remove(key)
        intFlows.remove(key)
    }

    override fun contains(key: String) = key in ints
    override fun getBoolean(key: String, defaultValue: Boolean) = defaultValue
    override fun observeBoolean(key: String, defaultValue: Boolean): Flow<Boolean> = MutableStateFlow(defaultValue)
    override fun setBoolean(key: String, value: Boolean) = Unit
    override fun getInt(key: String, defaultValue: Int) = ints[key] ?: defaultValue
    override fun getNullableInt(key: String, defaultValue: Int?) = ints[key] ?: defaultValue
    override fun observeInt(key: String, defaultValue: Int): Flow<Int> = intFlows.getOrPut(key) {
        MutableStateFlow(ints[key] ?: defaultValue)
    }
    override fun setInt(key: String, value: Int) {
        ints[key] = value
        intFlows.getOrPut(key) { MutableStateFlow(value) }.value = value
    }
    override fun getDouble(key: String, defaultValue: Double) = defaultValue
    override fun getNullableDouble(key: String, defaultValue: Double?) = defaultValue
    override fun observeDouble(key: String, defaultValue: Double): Flow<Double> = MutableStateFlow(defaultValue)
    override fun setDouble(key: String, value: Double) = Unit
    override fun getFloat(key: String, defaultValue: Float) = defaultValue
    override fun getNullableFloat(key: String, defaultValue: Float?) = defaultValue
    override fun observeFloat(key: String, defaultValue: Float): Flow<Float> = MutableStateFlow(defaultValue)
    override fun setFloat(key: String, value: Float) = Unit
    override fun getString(key: String, defaultValue: String) = defaultValue
    override fun getNullableString(key: String, defaultValue: String?) = defaultValue
    override fun observeString(key: String, defaultValue: String): Flow<String> = MutableStateFlow(defaultValue)
    override fun observeNullableString(key: String, defaultValue: String?): Flow<String?> = MutableStateFlow(defaultValue)
    override fun setString(key: String, value: String) = Unit
    override fun getStringSet(key: String, defaultValue: Set<String>) = defaultValue
    override fun observeStringSet(key: String, defaultValue: Set<String>): Flow<Set<String>> = MutableStateFlow(defaultValue)
    override fun setStringSet(key: String, value: Set<String>) = Unit
    override fun <T : Enum<T>> getEnum(key: String, defaultValue: T, factory: (String) -> T) = defaultValue
    override fun <T : Enum<T>> getEnumNullable(key: String, defaultValue: T?, factory: (String) -> T) = defaultValue
    override fun <T : Enum<T>> observeEnum(key: String, defaultValue: T, factory: (String) -> T): Flow<T> = MutableStateFlow(defaultValue)
    override fun <T : Enum<T>> observeEnumNullable(key: String, defaultValue: T?, factory: (String) -> T): Flow<T?> = MutableStateFlow(defaultValue)
    override fun <T : Enum<T>> setEnum(key: String, value: T, factory: (String) -> T) = Unit
}
