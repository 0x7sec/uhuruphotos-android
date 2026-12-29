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
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.checkable.SelectionMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

internal fun List<ClusterState>.mapClusterCels(selectedIds: Set<MediaIdModel<*>>): ImmutableList<ClusterState> {
    val empty = selectedIds.isEmpty()
    return map { cluster ->
        cluster.copy(cels = cluster.cels.map { cel ->
            cel.copy(
                selectionMode = when {
                    empty -> SelectionMode.UNDEFINED
                    cel.mediaItem.id in selectedIds -> SelectionMode.SELECTED
                    else -> SelectionMode.UNSELECTED
                }
            )
        }.toImmutableList())
    }.toImmutableList()
}
