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

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.usecase.Credentials
import org.json.JSONObject
import javax.inject.Inject

interface LocalServerVerifier {
    suspend fun canAuthenticate(serverUrl: String, credentials: Credentials): Boolean
}

class LocalLibrePhotosVerifier @Inject constructor() : LocalServerVerifier {

    override suspend fun canAuthenticate(serverUrl: String, credentials: Credentials): Boolean {
        val payload = JSONObject()
            .put("username", credentials.username)
            .put("password", credentials.password)
            .toString()
        val (success, body) = HttpProbeClient.postJson(
            "${serverUrl.removeSuffix("/")}/api/auth/token/obtain/",
            payload,
        )
        return success && body.contains("\"access\"")
    }
}
