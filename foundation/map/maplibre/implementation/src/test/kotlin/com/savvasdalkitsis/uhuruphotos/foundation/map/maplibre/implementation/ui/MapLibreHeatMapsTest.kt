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
package com.savvasdalkitsis.uhuruphotos.foundation.map.maplibre.implementation.ui

import com.savvasdalkitsis.uhuruphotos.foundation.map.api.model.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class MapLibreHeatMapsTest {

    private val berlin = LatLon(52.5, 13.4)
    private val munich = LatLon(48.1, 11.6)

    @Test
    fun `keeps duplicate coordinates in heatmap feature collection for density`() {
        val collection = createHeatMapFeatureCollection(listOf(berlin, berlin, munich))

        assertEquals(3, collection.features()?.size)
    }

    @Test
    fun `does not set a vector sourceLayer on GeoJSON heatmap layers`() {
        assertNull(heatmapGeoJsonSourceLayer())
    }

    @Test
    fun `does not reference missing mag property in heatmap or circle expressions`() {
        val allProperties = (heatmapLayerProperties().toList() + heatmapCircleProperties().toList()).joinToString {
            "${it.name}=${it.value}"
        }
        assertFalse(allProperties.contains("mag"))
        assertFalse(heatmapWeightExpression().toString().contains("mag"))
        assertFalse(heatmapCircleRadiusExpression().toString().contains("mag"))
        assertFalse(heatmapCircleColorExpression().toString().contains("mag"))
        assertFalse(heatmapCircleColorExpression().toString().contains("rgba"))
    }
}
