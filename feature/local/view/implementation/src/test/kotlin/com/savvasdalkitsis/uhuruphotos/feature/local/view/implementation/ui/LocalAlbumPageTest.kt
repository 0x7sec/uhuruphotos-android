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
package com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.test.core.app.ApplicationProvider
import coil.ImageLoader
import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.ClusterState
import com.savvasdalkitsis.uhuruphotos.feature.collage.view.api.ui.state.CollageState
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.ui.state.FeedMediaItemSyncDisplayState.ALWAYS_OFF
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.ui.state.FeedMediaItemSyncDisplayState.ALWAYS_ON
import com.savvasdalkitsis.uhuruphotos.feature.feed.view.api.ui.state.FeedMediaItemSyncDisplayState.SHOW_ON_SCROLL
import com.savvasdalkitsis.uhuruphotos.feature.gallery.view.api.ui.state.GalleryState
import com.savvasdalkitsis.uhuruphotos.feature.local.view.implementation.ui.state.LocalAlbumState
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LocalAlbumPageTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val syncedHash = MediaItemHashModel(Md5Hash("0123456789abcdef0123456789abcdef"), 4)
    private val localHash = MediaItemHashModel(Md5Hash("fedcba9876543210fedcba9876543210"), 4)

    @Test
    fun `evaluates sync state visibility from display mode and scroll state`() {
        assertTrue(shouldShowSyncState(ALWAYS_ON, isScrolling = false))
        assertFalse(shouldShowSyncState(ALWAYS_OFF, isScrolling = true))
        assertTrue(shouldShowSyncState(SHOW_ON_SCROLL, isScrolling = true))
        assertFalse(shouldShowSyncState(SHOW_ON_SCROLL, isScrolling = false))
    }

    @Test
    fun `shows synced and local cloud icons in local album when sync display is always on`() {
        showLocalAlbum(LocalAlbumState(albumId = 7, syncItemDisplay = ALWAYS_ON))

        composeRule.onNodeWithContentDescription("Media fully synced").assertExists()
        composeRule.onNodeWithContentDescription("Media is only local to this device").assertExists()
    }

    @Test
    fun `hides cloud icons in local album when sync display is always off`() {
        showLocalAlbum(LocalAlbumState(albumId = 7, syncItemDisplay = ALWAYS_OFF))

        composeRule.onAllNodesWithContentDescription("Media fully synced").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Media is only local to this device").assertCountEquals(0)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    private fun showLocalAlbum(albumState: LocalAlbumState) {
        val syncedId = GroupIdModel(
            listOf(
                RemoteIdModel("remote-1", false, syncedHash),
                LocalIdModel(1, 7, false, "content://media/1", "", syncedHash),
            ),
            isVideo = false,
            mediaHash = syncedHash,
        )
        val localId = LocalIdModel(2, 7, false, "content://media/2", "", localHash)
        val galleryState = GalleryState(
            title = Title.Text("Camera"),
            collageState = CollageState(
                clusters = persistentListOf(
                    ClusterState(
                        id = "day",
                        displayTitle = "Today",
                        cels = persistentListOf(
                            CelState(MediaItemInstanceModel(syncedId, syncedHash)),
                            CelState(MediaItemInstanceModel(localId, localHash)),
                        ),
                    )
                )
            ),
        )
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
                            LocalAlbumPage(galleryState to albumState) {}
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @OptIn(ExperimentalResourceApi::class)
    @Composable
    private fun ComposeResourcesContext() {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            PreviewContextConfigurationEffect()
        }
    }
}
