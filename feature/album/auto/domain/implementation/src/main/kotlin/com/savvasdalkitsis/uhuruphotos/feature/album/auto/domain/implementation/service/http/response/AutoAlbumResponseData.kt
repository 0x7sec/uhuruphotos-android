/*
Copyright 2023 Savvas Dalkitsis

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
package com.savvasdalkitsis.uhuruphotos.feature.album.auto.domain.implementation.service.http.response

import com.savvasdalkitsis.uhuruphotos.feature.db.domain.api.entities.media.DbRemoteMediaItemDetails
import com.savvasdalkitsis.uhuruphotos.feature.people.domain.api.service.http.response.PersonResponseData
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AutoAlbumResponseData(
    @field:Json(name = "created_on")
    val createdOn: String? = null,
    @field:Json(name = "favorited")
    val isFavorite: Boolean? = false,
    @field:Json(name = "gps_lat")
    val gpsLat: Double? = null,
    @field:Json(name = "gps_lon")
    val gpsLon: Double? = null,
    @field:Json(name = "id")
    val id: Int,
    @field:Json(name = "timestamp")
    val timestamp: String? = null,
    @field:Json(name = "title")
    val title: String? = null,
    @field:Json(name = "photos")
    val photos: List<AutoAlbumPhotoSummaryResponse> = emptyList(),
    @field:Json(name = "people")
    val people: List<PersonResponseData> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AutoAlbumPhotoSummaryResponse(
    @field:Json(name = "id")
    val id: String? = null,
    @field:Json(name = "image_hash")
    val imageHash: String,
    @field:Json(name = "exif_timestamp")
    val timestamp: String? = null,
    @field:Json(name = "square_thumbnail")
    val squareThumbnail: String? = null,
    @field:Json(name = "video")
    val video: Boolean? = false,
    @field:Json(name = "rating")
    val rating: Int? = 0,
)

fun AutoAlbumPhotoSummaryResponse.toMinimalDbModel() = DbRemoteMediaItemDetails(
    imageHash = imageHash,
    timestamp = timestamp,
    captions = null,
    location = null,
    thumbnailUrl = null,
    thumbnailHeight = null,
    thumbnailWidth = null,
    bigThumbnailUrl = null,
    smallThumbnailUrl = null,
    squareThumbnailUrl = squareThumbnail,
    bigSquareThumbnailUrl = null,
    smallSquareThumbnailUrl = null,
    tinySquareThumbnailUrl = null,
    video = video ?: false,
    rating = rating ?: 0,
    peopleNames = null,
    imagePath = null,
    remoteId = id,
    userCaption = null,
    things = null,
    ocrData = null,
)
