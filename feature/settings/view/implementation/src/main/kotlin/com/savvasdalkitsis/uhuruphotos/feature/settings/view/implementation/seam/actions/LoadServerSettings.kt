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
package com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.actions

import com.savvasdalkitsis.uhuruphotos.feature.auth.domain.api.model.ServerSelectionState
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.SettingsActionsContext
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.seam.SettingsMutation
import com.savvasdalkitsis.uhuruphotos.feature.settings.view.implementation.ui.state.SettingsState
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

data object LoadServerSettings : SettingsAction() {
    override fun SettingsActionsContext.handle(state: SettingsState) = merge(
        serverUseCase.observeLocalServerUrl()
            .map { SettingsMutation.SetLocalServerUrl(it.orEmpty()) },
        serverUseCase.observePublicServerUrl()
            .map { SettingsMutation.SetPublicServerUrl(it.orEmpty()) },
        serverUseCase.observeServerUrl()
            .map(SettingsMutation::SetActiveServerUrl),
        serverAutoSelector.observeState()
            .map { SettingsMutation.SetServerScanning(it is ServerSelectionState.Scanning) },
    )
}
