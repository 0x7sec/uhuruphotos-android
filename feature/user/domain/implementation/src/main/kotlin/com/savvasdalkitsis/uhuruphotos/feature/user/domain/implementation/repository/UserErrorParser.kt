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
package com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.repository

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import retrofit2.HttpException
import javax.inject.Inject

internal class UserErrorParser @Inject constructor(
    moshi: Moshi,
) {
    private val mapAdapter = moshi.adapter<Map<String, Any>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun normalizeError(throwable: Throwable): Throwable {
        if (throwable !is HttpException) return throwable
        val raw = runCatching { throwable.response()?.errorBody()?.string() }.getOrNull()
        val parsed = raw?.let(::extractMessage) ?: return throwable
        return IllegalStateException(parsed, throwable)
    }

    private fun extractMessage(raw: String): String? {
        val map = runCatching { mapAdapter.fromJson(raw) }.getOrNull() ?: return null
        val orderedKeys = listOf("current_password", "password", "email", "avatar", "detail", "message")
        for (key in orderedKeys) {
            firstText(map[key])?.let { return it }
        }
        return map.values.firstNotNullOfOrNull(::firstText)
    }

    private fun firstText(value: Any?): String? = when (value) {
        is String -> value.trim().takeIf { it.isNotEmpty() }
        is List<*> -> value.firstNotNullOfOrNull(::firstText)
        is Map<*, *> -> value.values.firstNotNullOfOrNull(::firstText)
        else -> null
    }
}
