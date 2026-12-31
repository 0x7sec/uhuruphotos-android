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
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrBlockState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrPointState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LightboxOcrGeometryTest {

    private fun block(
        id: Int,
        text: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) = LightboxOcrBlockState(
        id = id,
        text = text,
        topLeft = LightboxOcrPointState(left, top),
        topRight = LightboxOcrPointState(right, top),
        bottomRight = LightboxOcrPointState(right, bottom),
        bottomLeft = LightboxOcrPointState(left, bottom),
    )

    @Test
    fun `projects normalized coordinates onto letterboxed and zoomed image bounds`() {
        val bounds = Rect(left = 100f, top = 200f, right = 500f, bottom = 1000f)
        val projected = LightboxOcrGeometry.projectBlocks(
            blocks = listOf(block(0, "Hello", 0.25f, 0.5f, 0.75f, 0.6f)),
            imageBounds = bounds,
        )

        assertEquals(1, projected.size)
        val item = projected.first()
        assertEquals(Offset(200f, 600f), item.topLeft)
        assertEquals(Offset(400f, 600f), item.topRight)
        assertEquals(Offset(400f, 680f), item.bottomRight)
        assertEquals(Offset(200f, 680f), item.bottomLeft)
        assertEquals(200f, item.width, 0.01f)
        assertEquals(80f, item.height, 0.01f)
        assertEquals(0f, item.angleDegrees, 0.01f)
    }

    @Test
    fun `returns empty projection for empty bounds`() {
        val projected = LightboxOcrGeometry.projectBlocks(
            blocks = listOf(block(0, "Hi", 0.1f, 0.1f, 0.5f, 0.2f)),
            imageBounds = Rect.Zero,
        )

        assertTrue(projected.isEmpty())
    }

    @Test
    fun `hit tests exact quad interior and nearby padded edge`() {
        val bounds = Rect(0f, 0f, 1000f, 1000f)
        val projected = LightboxOcrGeometry.projectBlocks(
            blocks = listOf(
                block(0, "Top", 0.1f, 0.1f, 0.5f, 0.15f),
                block(1, "Bottom", 0.1f, 0.4f, 0.5f, 0.45f),
            ),
            imageBounds = bounds,
        )

        assertEquals(0, LightboxOcrGeometry.hitTestBlock(Offset(250f, 125f), projected, 16f)?.id)
        assertEquals(0, LightboxOcrGeometry.hitTestBlock(Offset(250f, 162f), projected, 16f)?.id)
        assertNull(LightboxOcrGeometry.hitTestBlock(Offset(250f, 250f), projected, 16f))
    }

    @Test
    fun `hit tests rotated quadrilateral accurately`() {
        val tilted = LightboxOcrBlockState(
            id = 7,
            text = "Tilted",
            topLeft = LightboxOcrPointState(0.5f, 0.2f),
            topRight = LightboxOcrPointState(0.8f, 0.5f),
            bottomRight = LightboxOcrPointState(0.7f, 0.6f),
            bottomLeft = LightboxOcrPointState(0.4f, 0.3f),
        )
        val projected = LightboxOcrGeometry.projectBlocks(listOf(tilted), Rect(0f, 0f, 1000f, 1000f))

        assertEquals(45f, projected.first().angleDegrees, 0.5f)
        assertNotNull(LightboxOcrGeometry.hitTestBlock(Offset(600f, 400f), projected, 0f))
        assertNull(LightboxOcrGeometry.hitTestBlock(Offset(420f, 550f), projected, 0f))
    }

    @Test
    fun `collects all blocks swept by a drag segment`() {
        val bounds = Rect(0f, 0f, 1000f, 1000f)
        val projected = LightboxOcrGeometry.projectBlocks(
            blocks = listOf(
                block(0, "Line 1", 0.1f, 0.1f, 0.8f, 0.15f),
                block(1, "Line 2", 0.1f, 0.2f, 0.8f, 0.25f),
                block(2, "Line 3", 0.1f, 0.7f, 0.8f, 0.75f),
            ),
            imageBounds = bounds,
        )

        val hitIds = LightboxOcrGeometry.blocksHitBySegment(
            start = Offset(300f, 120f),
            end = Offset(300f, 230f),
            blocks = projected,
            touchPaddingPx = 8f,
        )

        assertEquals(setOf(0, 1), hitIds)
    }
}
