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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapViewportFitterTest {

    @Test
    fun `returns null when points are empty or only null island coordinates`() {
        assertNull(MapViewportFitter.fitViewport(emptyList(), 360f, 360f))
        assertNull(MapViewportFitter.fitViewport(listOf(LatLon(0.0, 0.0)), 360f, 360f))
    }

    @Test
    fun `zooms to web max zoom for single point or tight cluster while ignoring null island`() {
        val lahore = LatLon(31.5204, 74.3587)
        val viewport = MapViewportFitter.fitViewport(
            points = listOf(LatLon(0.0, 0.0), lahore),
            widthDp = 360f,
            heightDp = 180f,
        )

        assertNotNull(viewport)
        assertEquals(lahore.lat, viewport!!.center.lat, 0.0001)
        assertEquals(lahore.lon, viewport.center.lon, 0.0001)
        assertEquals(MapViewportFitter.WEB_MAX_ZOOM, viewport.zoom, 0.001f)
    }

    @Test
    fun `frames regional photo points tightly with higher zoom on taller map than short preview`() {
        val lahore = LatLon(31.5204, 74.3587)
        val islamabad = LatLon(33.6844, 73.0479)

        val preview = MapViewportFitter.fitViewport(
            points = listOf(lahore, islamabad),
            widthDp = 360f,
            heightDp = 180f,
            paddingDp = 24f,
        )!!
        val fullMap = MapViewportFitter.fitViewport(
            points = listOf(lahore, islamabad),
            widthDp = 390f,
            heightDp = 440f,
            paddingDp = 40f,
        )!!

        assertTrue(preview.center.lat in lahore.lat..islamabad.lat)
        assertTrue(preview.center.lon in islamabad.lon..lahore.lon)
        assertTrue(preview.zoom in 4.5f..8.5f)
        assertTrue(fullMap.zoom > preview.zoom)
        assertTrue(fullMap.zoom <= MapViewportFitter.WEB_MAX_ZOOM)
    }
}
