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
package com.savvasdalkitsis.uhuruphotos.foundation.map.api.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.tan

object MapViewportFitter {

    private const val WORLD_TILE_DP = 512.0
    private const val MAX_MERCATOR_LAT = 85.051129
    private const val NULL_ISLAND_EPSILON = 1e-5
    private const val MIN_SPAN_EPSILON = 1e-6
    const val WEB_DEFAULT_PADDING_DP = 40f
    const val WEB_MAX_ZOOM = 10f
    const val MIN_ZOOM = 2f

    fun fitViewport(
        points: Collection<LatLon>,
        widthDp: Float,
        heightDp: Float,
        paddingDp: Float = WEB_DEFAULT_PADDING_DP,
        maxZoom: Float = WEB_MAX_ZOOM,
        minZoom: Float = MIN_ZOOM,
    ): Viewport? {
        val valid = points.filter(::isValidCoordinate)
        if (valid.isEmpty()) return null

        val minLat = valid.minOf { it.lat }.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
        val maxLat = valid.maxOf { it.lat }.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
        val minLon = valid.minOf { it.lon }
        val maxLon = valid.maxOf { it.lon }

        val minMercY = mercatorY(minLat)
        val maxMercY = mercatorY(maxLat)
        val centerLat = if (minLat == maxLat) minLat else inverseMercatorY((minMercY + maxMercY) * 0.5)
        val centerLon = (minLon + maxLon) * 0.5
        val center = LatLon(centerLat, centerLon)

        val lonFraction = (maxLon - minLon) / 360.0
        val latFraction = abs(maxMercY - minMercY) / (2.0 * PI)
        if (lonFraction < MIN_SPAN_EPSILON && latFraction < MIN_SPAN_EPSILON) {
            return Viewport(center, maxZoom.coerceAtLeast(minZoom))
        }

        val availableW = (widthDp - 2f * paddingDp).coerceAtLeast(64f).toDouble()
        val availableH = (heightDp - 2f * paddingDp).coerceAtLeast(64f).toDouble()
        val zoomX = if (lonFraction >= MIN_SPAN_EPSILON) {
            log2(availableW / (WORLD_TILE_DP * lonFraction))
        } else {
            maxZoom.toDouble()
        }
        val zoomY = if (latFraction >= MIN_SPAN_EPSILON) {
            log2(availableH / (WORLD_TILE_DP * latFraction))
        } else {
            maxZoom.toDouble()
        }
        val zoom = min(zoomX, zoomY).toFloat().coerceIn(minZoom, maxZoom)
        return Viewport(center, zoom)
    }

    private fun isValidCoordinate(point: LatLon): Boolean {
        if (!point.lat.isFinite() || !point.lon.isFinite()) return false
        if (point.lat !in -90.0..90.0 || point.lon !in -180.0..180.0) return false
        return !(abs(point.lat) < NULL_ISLAND_EPSILON && abs(point.lon) < NULL_ISLAND_EPSILON)
    }

    private fun mercatorY(latDegrees: Double): Double {
        val rad = Math.toRadians(latDegrees)
        return ln(tan(PI / 4.0 + rad / 2.0))
    }

    private fun inverseMercatorY(y: Double): Double =
        Math.toDegrees(2.0 * atan(exp(y)) - PI / 2.0)

    private fun log2(value: Double): Double = ln(value) / ln(2.0)
}
