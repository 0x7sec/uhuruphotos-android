/*
Copyright 2022 Savvas Dalkitsis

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
package com.savvasdalkitsis.uhuruphotos.feature.account.view.api.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.savvasdalkitsis.uhuruphotos.feature.account.view.api.ui.state.AccountOverviewState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.SyncState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.previewAvatarState
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.model.JobModel.FULL_FEED_SYNC
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.model.JobStatusModel.BlockedModel
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.model.JobStatusModel.IdleModel
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.model.JobStatusModel.InProgressModel
import com.savvasdalkitsis.uhuruphotos.feature.jobs.domain.api.model.JobStatusModel.QueuedModel
import com.savvasdalkitsis.uhuruphotos.feature.jobs.view.ui.state.JobState
import com.savvasdalkitsis.uhuruphotos.feature.sync.domain.api.model.SyncStatus.Enabled
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.PreviewAppTheme
import com.savvasdalkitsis.uhuruphotos.foundation.theme.api.themes.ThemeMode
import com.savvasdalkitsis.uhuruphotos.foundation.ui.api.ui.text.state.Title
import kotlinx.collections.immutable.persistentListOf

private val previewJobs = persistentListOf(
    JobState(Title.Text("Feed"), FULL_FEED_SYNC, IdleModel),
    JobState(Title.Text("Precache"), FULL_FEED_SYNC, BlockedModel),
    JobState(Title.Text("Local"), FULL_FEED_SYNC, InProgressModel(25)),
    JobState(Title.Text("Queued"), FULL_FEED_SYNC, QueuedModel),
)

private val previewLoggedInState = AccountOverviewState(
    showLogIn = false,
    showUserAndServerDetails = true,
    showUploads = true,
    showCloudSync = true,
    cloudBackUpStatus = Enabled,
    avatarState = previewAvatarState,
    jobs = previewJobs,
)

@Preview
@Composable
internal fun AccountOverviewPreview() {
    PreviewAppTheme {
        AccountOverview(
            modifier = Modifier.fillMaxWidth(),
            state = previewLoggedInState,
        )
    }
}

@Preview
@Composable
internal fun AccountOverviewDarkPreview() {
    PreviewAppTheme(themeMode = ThemeMode.DARK_MODE) {
        AccountOverview(
            modifier = Modifier.fillMaxWidth(),
            state = previewLoggedInState,
        )
    }
}

@Preview
@Composable
internal fun AccountOverviewPreviewLoggedOut() {
    PreviewAppTheme {
        AccountOverview(
            modifier = Modifier.fillMaxWidth(),
            state = AccountOverviewState(
                showLogIn = true,
                showUserAndServerDetails = false,
                avatarState = AvatarState(syncState = SyncState.GOOD),
                jobs = persistentListOf(
                    JobState(Title.Text("Local"), FULL_FEED_SYNC, InProgressModel(25)),
                ),
            ),
        )
    }
}

@Preview
@Composable
internal fun AccountOverviewPreviewSmall() {
    PreviewAppTheme {
        Box(modifier = Modifier.height(320.dp)) {
            AccountOverview(
                modifier = Modifier.fillMaxWidth(),
                state = previewLoggedInState,
            )
        }
    }
}
