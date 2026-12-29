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
package com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.seam

import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.ClusterState
import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.CollageState
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui.state.GalleryState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.view.api.ui.state.CelState
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.checkable.SelectionMode
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryMutationTest {

    private val hash = MediaItemHashModel(Md5Hash("hash"), 1)
    private val first = LocalIdModel(1, 1, false, "content://1", "", hash)
    private val second = LocalIdModel(2, 1, false, "content://2", "", hash)

    private fun cel(id: LocalIdModel, mode: SelectionMode = SelectionMode.UNDEFINED) = CelState(
        mediaItem = mockk<MediaItemModel> {
            every { this@mockk.id } returns id
        },
        selectionMode = mode,
    )

    private fun gallery(vararg cels: CelState) = GalleryState(
        collageState = CollageState(
            clusters = persistentListOf(
                ClusterState(
                    id = "cluster",
                    cels = persistentListOf(*cels),
                )
            )
        )
    )

    @Test
    fun `marks selected cels and exposes them as the selection`() {
        val state = gallery(cel(first), cel(second))

        val updated = GalleryMutation.SelectionChanged(setOf(second)).reduce(state)

        assertEquals(
            listOf(SelectionMode.UNSELECTED, SelectionMode.SELECTED),
            updated.collageState.clusters.single().cels.map { it.selectionMode },
        )
        assertEquals(listOf(second), updated.selectedCels.map { it.mediaItem.id })
        assertTrue(updated.hasSelection)
    }

    @Test
    fun `clears all selection modes back to undefined`() {
        val state = gallery(cel(first, SelectionMode.SELECTED), cel(second, SelectionMode.UNSELECTED))

        val updated = GalleryMutation.ClearSelection.reduce(state)

        assertTrue(updated.collageState.clusters.single().cels.all { it.selectionMode == SelectionMode.UNDEFINED })
        assertFalse(updated.hasSelection)
        assertTrue(updated.selectedCels.isEmpty())
    }

    @Test
    fun `selection mode is undefined when there is no selection`() {
        val state = gallery(cel(first, SelectionMode.SELECTED))

        val updated = GalleryMutation.SelectionChanged(emptySet()).reduce(state)

        assertFalse(updated.hasSelection)
        assertTrue(updated.collageState.clusters.single().cels.all { it.selectionMode == SelectionMode.UNDEFINED })
    }

    @Test
    fun `a new cel defaults to undefined selection mode`() {
        val item = mockk<MediaItemModel> {
            every { id } returns first
        }

        assertEquals(SelectionMode.UNDEFINED, CelState(item).selectionMode)
    }
}
