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
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrCursorState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrPointState
import com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.state.LightboxOcrSelectionRangeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LightboxOcrTextMetricsTest {

    private val bounds = Rect(0f, 0f, 1000f, 1000f)

    private fun projectedBlocks(): List<ProjectedOcrBlock> = LightboxOcrGeometry.projectBlocks(
        blocks = listOf(
            LightboxOcrBlockState(
                id = 0,
                text = "Hello World",
                topLeft = LightboxOcrPointState(0.1f, 0.1f),
                topRight = LightboxOcrPointState(0.9f, 0.1f),
                bottomRight = LightboxOcrPointState(0.9f, 0.2f),
                bottomLeft = LightboxOcrPointState(0.1f, 0.2f),
            ),
            LightboxOcrBlockState(
                id = 1,
                text = "Code: 12345",
                topLeft = LightboxOcrPointState(0.1f, 0.3f),
                topRight = LightboxOcrPointState(0.9f, 0.3f),
                bottomRight = LightboxOcrPointState(0.9f, 0.4f),
                bottomLeft = LightboxOcrPointState(0.1f, 0.4f),
            ),
        ),
        imageBounds = bounds,
    )

    @Test
    fun `maps character fractions monotonically from zero to one and round trips indices`() {
        val text = "Invoice #42"
        val fractions = LightboxOcrTextMetrics.charFractions(text)

        assertEquals(text.length + 1, fractions.size)
        assertEquals(0f, fractions.first(), 0.0001f)
        assertEquals(1f, fractions.last(), 0.0001f)
        for (i in 0..text.length) {
            val frac = LightboxOcrTextMetrics.fractionForCharIndex(text, i)
            assertEquals(i, LightboxOcrTextMetrics.charIndexForFraction(text, frac))
        }
    }

    @Test
    fun `resolves cursor inside block and nearest block across lines`() {
        val blocks = projectedBlocks()

        val startOfFirst = LightboxOcrTextMetrics.resolveCursor(Offset(100f, 150f), blocks)
        val midFirst = LightboxOcrTextMetrics.resolveCursor(Offset(500f, 150f), blocks)
        val endSecond = LightboxOcrTextMetrics.resolveCursor(Offset(950f, 360f), blocks)

        assertEquals(LightboxOcrCursorState(0, 0), startOfFirst)
        assertEquals(0, midFirst!!.blockIndex)
        assertTrue(midFirst.charIndex in 4..7)
        assertEquals(LightboxOcrCursorState(1, "Code: 12345".length), endSecond)
    }

    @Test
    fun `coerces identical anchor and moving cursors to keep at least one character selected`() {
        val blocks = projectedBlocks()
        val same = LightboxOcrCursorState(0, 3)

        val range = LightboxOcrTextMetrics.coerceNonEmptyRange(same, same, blocks)

        assertNotNull(range)
        assertEquals(LightboxOcrCursorState(0, 3), range!!.start)
        assertEquals(LightboxOcrCursorState(0, 4), range.end)

        val atEnd = LightboxOcrCursorState(0, blocks[0].text.length)
        val endRange = LightboxOcrTextMetrics.coerceNonEmptyRange(atEnd, atEnd, blocks)
        assertEquals(blocks[0].text.length - 1, endRange!!.start.charIndex)
        assertEquals(blocks[0].text.length, endRange.end.charIndex)
    }

    @Test
    fun `computes start and end handle anchors and hit tests each handle accurately`() {
        val blocks = projectedBlocks()
        val range = LightboxOcrSelectionRangeState(
            start = LightboxOcrCursorState(0, 0),
            end = LightboxOcrCursorState(0, blocks[0].text.length),
        )

        val handles = LightboxOcrTextMetrics.computeHandles(range, blocks, knobOffsetPx = 20f)
        assertNotNull(handles)
        assertEquals(Offset(100f, 100f), handles!!.start.caretTop)
        assertEquals(Offset(100f, 200f), handles.start.caretBottom)
        assertEquals(Offset(900f, 100f), handles.end.caretTop)
        assertEquals(Offset(900f, 200f), handles.end.caretBottom)
        assertTrue(handles.start.knobCenter.x < handles.start.caretBottom.x)
        assertTrue(handles.end.knobCenter.x > handles.end.caretBottom.x)

        assertEquals(
            OcrDragHandle.START,
            LightboxOcrTextMetrics.hitTestHandle(handles.start.knobCenter, handles, 30f),
        )
        assertEquals(
            OcrDragHandle.END,
            LightboxOcrTextMetrics.hitTestHandle(handles.end.knobCenter, handles, 30f),
        )
        assertNull(
            LightboxOcrTextMetrics.hitTestHandle(Offset(500f, 500f), handles, 30f),
        )
    }
}
