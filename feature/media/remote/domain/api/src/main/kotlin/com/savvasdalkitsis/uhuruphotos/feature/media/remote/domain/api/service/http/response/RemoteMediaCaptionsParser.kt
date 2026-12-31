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
package com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.service.http.response

import java.util.Locale

object RemoteMediaCaptionsParser {

    private val preferredTagModels = listOf(
        "openclip_vitb32",
        "siglip2",
        "siglip",
        "places365",
    )

    fun extractUserCaption(captionsJson: Map<String, Any?>?): String? =
        (captionsJson?.get("user_caption") as? String)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    fun extractThings(captionsJson: Map<String, Any?>?): List<String> {
        if (captionsJson.isNullOrEmpty()) return emptyList()
        for (modelKey in preferredTagModels) {
            val tags = tagsFromModelEntry(captionsJson[modelKey])
            if (tags.isNotEmpty()) return deduplicate(tags)
        }
        for ((_, value) in captionsJson) {
            val tags = tagsFromModelEntry(value)
            if (tags.isNotEmpty()) return deduplicate(tags)
        }
        val legacyPlaces = captionsJson["places365"] as? Map<*, *>
        if (legacyPlaces != null) {
            val combined = stringList(legacyPlaces["categories"]) + stringList(legacyPlaces["attributes"])
            if (combined.isNotEmpty()) return deduplicate(combined)
        }
        return emptyList()
    }

    private fun tagsFromModelEntry(entry: Any?): List<String> {
        val map = entry as? Map<*, *> ?: return emptyList()
        return stringList(map["tags"])
    }

    private fun stringList(value: Any?): List<String> =
        (value as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()

    private fun deduplicate(raw: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (item in raw) {
            if (seen.add(item.lowercase(Locale.US))) {
                result += item
            }
        }
        return result
    }
}
