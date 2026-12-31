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

import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.OcrBlockModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.OcrDataModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.OcrPointModel
import com.squareup.moshi.Moshi
import kotlin.math.hypot

object RemoteMediaOcrCodec {

    private val adapter = Moshi.Builder().build().adapter(RemoteMediaOcrResponse::class.java)

    fun encode(response: RemoteMediaOcrResponse?): String? {
        val sanitized = sanitize(response) ?: return null
        return adapter.toJson(sanitized)
    }

    fun decode(rawJson: String?): OcrDataModel? {
        if (rawJson.isNullOrBlank()) return null
        val parsed = runCatching { adapter.fromJson(rawJson) }.getOrNull() ?: return null
        return toDomainModel(parsed)
    }

    fun toDomainModel(response: RemoteMediaOcrResponse?): OcrDataModel? {
        val sanitized = sanitize(response) ?: return null
        val blocks = sanitized.blocks.orEmpty().mapIndexedNotNull { index, block ->
            block.toDomainBlock(index)
        }
        val text = sanitized.text.orEmpty()
        if (text.isBlank() && blocks.isEmpty()) return null
        return OcrDataModel(fullText = text, blocks = blocks)
    }

    private fun sanitize(response: RemoteMediaOcrResponse?): RemoteMediaOcrResponse? {
        if (response == null) return null
        val validBlocks = response.blocks.orEmpty().mapNotNull(::sanitizeBlock)
        val trimmedText = response.text?.trim().orEmpty()
        val resolvedText = trimmedText.ifEmpty {
            validBlocks.joinToString(separator = "\n") { it.text.orEmpty() }
        }
        if (resolvedText.isBlank() && validBlocks.isEmpty()) return null
        return RemoteMediaOcrResponse(
            text = resolvedText,
            blocks = validBlocks,
        )
    }

    private fun sanitizeBlock(block: RemoteMediaOcrBlockResponse): RemoteMediaOcrBlockResponse? {
        val text = block.text?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val quad = parseQuad(block.box) ?: return null
        val confidence = block.confidence?.takeIf(Double::isFinite)
        return RemoteMediaOcrBlockResponse(
            text = text,
            box = quad.map { listOf(it.x.toDouble(), it.y.toDouble()) },
            confidence = confidence,
        )
    }

    private fun RemoteMediaOcrBlockResponse.toDomainBlock(id: Int): OcrBlockModel? {
        val blockText = text?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val quad = parseQuad(box) ?: return null
        return OcrBlockModel(
            id = id,
            text = blockText,
            topLeft = quad[0],
            topRight = quad[1],
            bottomRight = quad[2],
            bottomLeft = quad[3],
            confidence = confidence?.takeIf(Double::isFinite)?.toFloat(),
        )
    }

    private fun parseQuad(rawBox: List<List<Double>>?): List<OcrPointModel>? {
        if (rawBox == null || rawBox.size != 4) return null
        val points = rawBox.map { parsePoint(it) ?: return null }
        val width = hypot(
            (points[1].x - points[0].x).toDouble(),
            (points[1].y - points[0].y).toDouble(),
        )
        val height = hypot(
            (points[3].x - points[0].x).toDouble(),
            (points[3].y - points[0].y).toDouble(),
        )
        if (width <= 0.0 || height <= 0.0) return null
        return points
    }

    private fun parsePoint(pair: List<Double>): OcrPointModel? {
        if (pair.size != 2) return null
        val x = pair[0]
        val y = pair[1]
        if (!x.isFinite() || !y.isFinite()) return null
        return OcrPointModel(x.toFloat(), y.toFloat())
    }
}
