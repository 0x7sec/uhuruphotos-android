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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.ocr

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrBlockState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrPointState
import me.saket.telephoto.ExperimentalTelephotoApi
import me.saket.telephoto.zoomable.Viewport
import me.saket.telephoto.zoomable.ZoomableContent
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.spatial.CoordinateSpace
import me.saket.telephoto.zoomable.spatial.SpatialRect
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class ProjectedOcrBlock(
    val id: Int,
    val text: String,
    val topLeft: Offset,
    val topRight: Offset,
    val bottomRight: Offset,
    val bottomLeft: Offset,
) {
    val vertices: List<Offset> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    val width: Float = hypot(topRight.x - topLeft.x, topRight.y - topLeft.y)
    val height: Float = hypot(bottomLeft.x - topLeft.x, bottomLeft.y - topLeft.y)
    val area: Float = width * height
    val angleDegrees: Float = (atan2(topRight.y - topLeft.y, topRight.x - topLeft.x) * 180.0 / PI).toFloat()

    val boundingBox: Rect = Rect(
        left = minOf(topLeft.x, topRight.x, bottomRight.x, bottomLeft.x),
        top = minOf(topLeft.y, topRight.y, bottomRight.y, bottomLeft.y),
        right = maxOf(topLeft.x, topRight.x, bottomRight.x, bottomLeft.x),
        bottom = maxOf(topLeft.y, topRight.y, bottomRight.y, bottomLeft.y),
    )
}

object LightboxOcrGeometry {

    @OptIn(ExperimentalTelephotoApi::class)
    fun imageViewportBounds(zoomableState: ZoomableState): Rect {
        val transformation = zoomableState.contentTransformation
        val size = transformation.contentSize
        if (!transformation.isSpecified || size == Size.Unspecified || size.width <= 0f || size.height <= 0f) {
            return with(zoomableState.coordinateSystem) {
                contentBounds.rectIn(CoordinateSpace.Viewport)
            }
        }
        return with(zoomableState.coordinateSystem) {
            SpatialRect(
                rect = Rect(Offset.Zero, size),
                space = CoordinateSpace.ZoomableContent,
            ).rectIn(CoordinateSpace.Viewport)
        }
    }

    fun projectBlocks(
        blocks: List<LightboxOcrBlockState>,
        imageBounds: Rect,
    ): List<ProjectedOcrBlock> {
        if (!imageBounds.width.isFinite() || !imageBounds.height.isFinite()) return emptyList()
        if (imageBounds.width <= 0f || imageBounds.height <= 0f) return emptyList()
        return blocks.mapNotNull { block -> projectBlock(block, imageBounds) }
    }

    fun hitTestBlock(
        point: Offset,
        blocks: List<ProjectedOcrBlock>,
        touchPaddingPx: Float,
    ): ProjectedOcrBlock? {
        val exactMatch = blocks
            .filter { pointInQuad(point, it.vertices) }
            .minByOrNull { it.area }
        if (exactMatch != null) return exactMatch
        if (touchPaddingPx <= 0f) return null
        return blocks
            .filter { pointNearBoundingBox(point, it.boundingBox, touchPaddingPx) }
            .map { it to distanceToPolygonEdges(point, it.vertices) }
            .filter { (_, distance) -> distance <= touchPaddingPx }
            .minByOrNull { (_, distance) -> distance }
            ?.first
    }

    fun blocksHitBySegment(
        start: Offset,
        end: Offset,
        blocks: List<ProjectedOcrBlock>,
        touchPaddingPx: Float,
    ): Set<Int> {
        if (blocks.isEmpty()) return emptySet()
        val distance = hypot(end.x - start.x, end.y - start.y)
        val stepSize = max(4f, touchPaddingPx * 0.5f)
        val steps = max(1, ceil(distance / stepSize).toInt())
        val hits = LinkedHashSet<Int>()
        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            val sample = Offset(
                x = start.x + (end.x - start.x) * t,
                y = start.y + (end.y - start.y) * t,
            )
            hitTestBlock(sample, blocks, touchPaddingPx)?.let { hits += it.id }
        }
        return hits
    }

    private fun projectBlock(
        block: LightboxOcrBlockState,
        imageBounds: Rect,
    ): ProjectedOcrBlock? {
        val projected = ProjectedOcrBlock(
            id = block.id,
            text = block.text,
            topLeft = projectPoint(block.topLeft, imageBounds),
            topRight = projectPoint(block.topRight, imageBounds),
            bottomRight = projectPoint(block.bottomRight, imageBounds),
            bottomLeft = projectPoint(block.bottomLeft, imageBounds),
        )
        return projected.takeIf {
            it.width.isFinite() && it.height.isFinite() && it.width > 0f && it.height > 0f
        }
    }

    private fun projectPoint(point: LightboxOcrPointState, bounds: Rect) = Offset(
        x = bounds.left + point.x * bounds.width,
        y = bounds.top + point.y * bounds.height,
    )

    private fun pointNearBoundingBox(point: Offset, box: Rect, padding: Float): Boolean =
        point.x in (box.left - padding)..(box.right + padding) &&
            point.y in (box.top - padding)..(box.bottom + padding)

    private fun pointInQuad(point: Offset, vertices: List<Offset>): Boolean {
        var inside = false
        var j = vertices.lastIndex
        for (i in vertices.indices) {
            val vi = vertices[i]
            val vj = vertices[j]
            val crossesY = (vi.y > point.y) != (vj.y > point.y)
            if (crossesY) {
                val intersectX = (vj.x - vi.x) * (point.y - vi.y) / (vj.y - vi.y) + vi.x
                if (point.x < intersectX) {
                    inside = !inside
                }
            }
            j = i
        }
        return inside
    }

    private fun distanceToPolygonEdges(point: Offset, vertices: List<Offset>): Float {
        var minDistance = Float.MAX_VALUE
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            minDistance = min(minDistance, distanceToSegment(point, a, b))
        }
        return minDistance
    }

    private fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq == 0f) return hypot(p.x - a.x, p.y - a.y)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + t * dx
        val projY = a.y + t * dy
        return hypot(p.x - projX, p.y - projY)
    }
}
