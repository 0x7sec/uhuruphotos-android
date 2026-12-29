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

import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CelSelectionListTest {

    private val first = LocalIdModel(1, 1, false, "content://1", "", MediaItemHashModel(Md5Hash("1"), 1))
    private val second = LocalIdModel(2, 1, false, "content://2", "", MediaItemHashModel(Md5Hash("2"), 1))

    @Test
    fun `selects and deselects ids`() = runTest {
        val list = CelSelectionList()

        list.select(first)
        list.select(second)

        assertEquals(setOf(first, second), list.ids.first())

        list.deselect(first)

        assertEquals(setOf(second), list.ids.first())
    }

    @Test
    fun `clears the selection`() = runTest {
        val list = CelSelectionList()
        list.select(first)

        list.clear()

        assertEquals(emptySet<Any>(), list.ids.first())
    }
}
