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
package com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.test.core.app.ApplicationProvider
import coil.ImageLoader
import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.ClusterState
import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.CollageState
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.seam.action.ChangeGallerySorting
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.seam.action.GalleryAction
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui.state.GallerySortingState
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui.state.GalleryState
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.GroupIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.LocalIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaIdModel.RemoteIdModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemHashModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.domain.api.model.MediaItemInstanceModel
import com.savvasdalkitsis.uhuruphotos.feature.media.common.view.api.ui.state.CelState
import com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.api.model.Md5Hash
import com.savvasdalkitsis.uhuruphotos.foundation.image.api.LocalAnimatedVideoThumbnails
import com.savvasdalkitsis.uhuruphotos.foundation.image.api.model.LocalThumbnailImageLoader
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.LocalNavigator
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.window.LocalWindowSize
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.text.state.Title
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val longTitle = "A trip through every small village along the northern coast in late summer"
    private val actions = mutableListOf<GalleryAction>()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    private fun showGallery(showSyncState: Boolean = false, state: () -> GalleryState) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            ComposeResourcesContext()
            CompositionLocalProvider(
                LocalAnimatedVideoThumbnails provides false,
                LocalThumbnailImageLoader provides remember { ImageLoader(context) },
                LocalNavigator provides remember { mockk(relaxed = true) },
                LocalWindowSize provides WindowSizeClass.calculateFromSize(DpSize(400.dp, 800.dp)),
            ) {
                SharedTransitionLayout {
                    AnimatedContent(targetState = Unit) {
                        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
                            Gallery(
                                modifier = Modifier,
                                titleSharedElementId = null,
                                state = state(),
                                showSyncState = showSyncState,
                                additionalActionBarContent = {},
                                emptyContent = { Text("Nothing here") },
                                action = { actions += it },
                            )
                        }
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    @Composable
    private fun ComposeResourcesContext() {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            PreviewContextConfigurationEffect()
        }
    }

    @Test
    fun `keeps a long title on a single line`() {
        composeRule.setContent {
            CompositionLocalProvider(LocalNavigator provides mockk(relaxed = true)) {
                Box(Modifier.width(320.dp)) {
                    SharedTransitionLayout {
                        Gallery(state = GalleryState(title = Title.Text(longTitle)), action = {})
                    }
                }
            }
        }

        val titles = composeRule.onAllNodesWithText(longTitle).fetchSemanticsNodes()
        val lineCounts = titles.map { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            layouts.single().lineCount
        }
        assertEquals(listOf(1), lineCounts.distinct())
    }

    @Test
    fun `toggles the sorting when the sorting icon is clicked`() {
        showGallery { GalleryState(sorting = GallerySortingState.DATE_DESC) }

        composeRule.onNodeWithContentDescription("Sorting").performClick()

        assertEquals(listOf<GalleryAction>(ChangeGallerySorting(GallerySortingState.DATE_ASC)), actions)
    }

    @Test
    fun `shows the latest title when the state changes`() {
        var state by mutableStateOf(GalleryState(title = Title.Text("Summer")))
        showGallery { state }

        state = GalleryState(title = Title.Text("Winter"))

        composeRule.onNodeWithText("Winter").assertExists()
    }

    @Test
    fun `shows sync state icons when enabled`() {
        val hash = MediaItemHashModel(Md5Hash("0123456789abcdef0123456789abcdef"), 1)
        val synced = GroupIdModel(
            listOf(RemoteIdModel("remote", false, hash), LocalIdModel(1, 2, false, "content://1", "", hash)),
            isVideo = false,
            mediaHash = hash,
        )
        showGallery(showSyncState = true) {
            GalleryState(
                title = Title.Text("Camera"),
                collageState = CollageState(
                    clusters = persistentListOf(
                        ClusterState(
                            id = "day",
                            displayTitle = "Today",
                            cels = persistentListOf(CelState(MediaItemInstanceModel(synced, hash))),
                        )
                    )
                ),
            )
        }

        composeRule.onNodeWithContentDescription("Media fully synced").assertExists()
    }
}
