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
package com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.service.http.response

import com.savvasdalkitsis.uhuruphotos.feature.media.remote.domain.api.service.http.response.RemoteMediaItemSummaryResponse
import com.savvasdalkitsis.uhuruphotos.feature.search.domain.implementation.model.SearchHitModel
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SearchResponse(
    @field:Json(name = "id")
    val id: String? = null,
    @field:Json(name = "image_hash")
    val imageHash: String? = null,
    @field:Json(name = "dominantColor")
    val dominantColor: String? = null,
    @field:Json(name = "url")
    val url: String? = null,
    @field:Json(name = "date")
    val date: String? = null,
    @field:Json(name = "birthTime")
    val birthTime: String? = null,
    @field:Json(name = "aspectRatio")
    val aspectRatio: Float? = null,
    @field:Json(name = "type")
    val type: String? = null,
    @field:Json(name = "video_length")
    val videoLength: String? = null,
    @field:Json(name = "rating")
    val rating: Int? = null,
    @field:Json(name = "exif_gps_lat")
    val lat: String? = null,
    @field:Json(name = "exif_gps_lon")
    val lon: String? = null,
    @field:Json(name = "location")
    val location: String? = null,
    @field:Json(name = "items")
    val items: List<RemoteMediaItemSummaryResponse>? = null,
)

private const val NO_TIMESTAMP = "No timestamp"

fun SearchResponse.toSearchHits(): List<SearchHitModel> = when (items) {
    null -> listOfNotNull(
        id?.let { itemId ->
            SearchHitModel(
                photoId = itemId,
                date = dayOf(date),
                location = location,
                summary = toSummaryResponse(itemId),
            )
        }
    )
    else -> items.map {
        SearchHitModel(
            photoId = it.id,
            date = dayOf(date),
            location = location,
            summary = it,
        )
    }
}

private fun SearchResponse.toSummaryResponse(itemId: String): RemoteMediaItemSummaryResponse? =
    if (imageHash != null || url != null || type != null || rating != null || aspectRatio != null || dominantColor != null) {
        RemoteMediaItemSummaryResponse(
            id = itemId,
            imageHash = imageHash,
            dominantColor = dominantColor,
            url = url,
            location = location,
            date = date,
            birthTime = birthTime,
            aspectRatio = aspectRatio,
            type = type,
            videoLength = videoLength,
            rating = rating,
            lat = lat,
            lon = lon,
        )
    } else {
        null
    }

private fun dayOf(date: String?): String {
    val trimmed = date?.trim().orEmpty()
    return when {
        trimmed.isEmpty() || trimmed.equals(NO_TIMESTAMP, ignoreCase = true) -> NO_TIMESTAMP
        else -> trimmed.take(DAY_LENGTH)
    }
}

private const val DAY_LENGTH = 10
