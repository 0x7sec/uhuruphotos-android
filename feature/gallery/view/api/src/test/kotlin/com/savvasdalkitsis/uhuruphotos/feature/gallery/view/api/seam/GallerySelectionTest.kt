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
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.view.api.ui.state.CelState
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.checkable.SelectionMode
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Test
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemModel

class GallerySelectionTest {

    private val hash = MediaItemHashModel(Md5Hash("hash"), 1)
    private val first = LocalIdModel(1, 1, false, "content://1", "", hash)
    private val second = LocalIdModel(2, 1, false, "content://2", "", hash)

    private fun cel(id: LocalIdModel) = CelState(
        mediaItem = mockk<MediaItemModel> {
            every { this@mockk.id } returns id
        }
    )

    private val clusters = listOf(
        ClusterState(id = "c", cels = persistentListOf(cel(first), cel(second)))
    )

    @Test
    fun `marks cels in the selection as selected and the rest as unselected`() {
        val result = clusters.mapClusterCels(setOf(second)).single().cels

        assertEquals(
            listOf(SelectionMode.UNSELECTED, SelectionMode.SELECTED),
            result.map { it.selectionMode },
        )
    }

    @Test
    fun `leaves selection modes undefined when the selection is empty`() {
        val result = clusters.mapClusterCels(emptySet()).single().cels

        assertEquals(
            listOf(SelectionMode.UNDEFINED, SelectionMode.UNDEFINED),
            result.map { it.selectionMode },
        )
    }
}
