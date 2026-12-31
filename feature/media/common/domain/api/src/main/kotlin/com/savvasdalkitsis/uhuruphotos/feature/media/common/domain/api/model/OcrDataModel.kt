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
package com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model

data class OcrPointModel(
    val x: Float,
    val y: Float,
)

data class OcrBlockModel(
    val id: Int,
    val text: String,
    val topLeft: OcrPointModel,
    val topRight: OcrPointModel,
    val bottomRight: OcrPointModel,
    val bottomLeft: OcrPointModel,
    val confidence: Float? = null,
)

data class OcrDataModel(
    val fullText: String,
    val blocks: List<OcrBlockModel> = emptyList(),
) {
    val hasText: Boolean get() = fullText.isNotBlank() || blocks.isNotEmpty()
    val hasBlocks: Boolean get() = blocks.isNotEmpty()
}
