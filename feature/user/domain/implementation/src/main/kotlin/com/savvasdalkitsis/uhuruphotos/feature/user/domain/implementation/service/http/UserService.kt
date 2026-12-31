/*
Copyright 2024 Savvas Dalkitsis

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
package com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.service.http

import com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.service.http.request.UpdateUserRequestData
import com.savvasdalkitsis.uhuruphotos.feature.user.domain.implementation.service.http.response.UserResponseData
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.Part
import retrofit2.http.Path
import se.ansman.dagger.auto.retrofit.AutoProvideService
import javax.inject.Singleton

@AutoProvideService
@Singleton
internal interface UserService {

    @GET("/api/user/{id}/")
    suspend fun getUser(@Path("id") id: String): UserResponseData

    @PATCH("/api/user/{id}/")
    suspend fun updateUser(
        @Path("id") id: String,
        @Body request: UpdateUserRequestData,
    ): UserResponseData

    @Multipart
    @PATCH("/api/user/{id}/")
    suspend fun uploadAvatar(
        @Path("id") id: String,
        @Part avatar: MultipartBody.Part,
    ): UserResponseData
}