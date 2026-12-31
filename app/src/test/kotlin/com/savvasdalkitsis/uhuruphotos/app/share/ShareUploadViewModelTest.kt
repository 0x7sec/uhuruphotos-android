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
package com.savvasdalkitsis.uhuruphotos.app.share

import android.content.ContentResolver
import android.content.Intent
import com.savvasdalkitsis.uhuruphotos.feature.avatar.domain.api.usecase.AvatarUseCase
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.ServerKindState
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadEnqueueResult
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CanUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CannotUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.NotSetUpWithAServer
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.UnableToCheck
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShareUploadViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val parser: SharedIntentParser = mockk()
    private val uploadUseCase: UploadUseCase = mockk()
    private val sharedUploadUseCase: SharedUploadUseCase = mockk()
    private val avatar = AvatarState(
        userFullName = "Mukhlas",
        serverKind = ServerKindState.LOCAL,
    )
    private val avatarUseCase = AvatarUseCase { flowOf(avatar) }
    private val resolver: ContentResolver = mockk()
    private val intent: Intent = mockk()
    private val photo = SharedPreviewItem("content://1", "a.jpg", "image/jpeg", 1024L, false)
    private val video = SharedPreviewItem("content://2", "b.mp4", "video/mp4", 4096L, true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = ShareUploadViewModel(
        sharedIntentParser = parser,
        uploadUseCase = uploadUseCase,
        sharedUploadUseCase = sharedUploadUseCase,
        avatarUseCase = avatarUseCase,
    ).apply {
        ioDispatcher = dispatcher
    }

    @Test
    fun `loads ready state, removes item, stages remaining item, and emits queued event`() = runTest(dispatcher) {
        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(listOf(photo, video), skippedCount = 1)
        coEvery { uploadUseCase.canUpload() } returns CanUpload
        coEvery { sharedUploadUseCase.stageAndEnqueue(any(), any()) } coAnswers {
            secondArg<suspend (Int, Int) -> Unit>().invoke(1, 1)
            SharedUploadEnqueueResult(queuedCount = 1, failedCount = 0)
        }
        val vm = viewModel()
        val events = mutableListOf<ShareUploadEvent>()
        val collectJob = launch { vm.events.collect(events::add) }

        vm.initialize(intent, resolver)
        advanceUntilIdle()

        val ready = vm.state.value.phase as ShareUploadPhase.Ready
        assertEquals(2, ready.items.size)
        assertEquals(1, ready.skippedCount)
        assertEquals(avatar, vm.state.value.avatarState)

        vm.removeItem(photo.uri)
        assertEquals(listOf(video), (vm.state.value.phase as ShareUploadPhase.Ready).items)

        vm.startUpload()
        advanceUntilIdle()

        assertEquals(listOf(ShareUploadEvent.Queued(1, 0)), events)
        collectJob.cancel()
    }

    @Test
    fun `handles empty media, not signed in, unavailable with retry, staging failure, and cancel`() = runTest(dispatcher) {
        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(emptyList(), 2)
        val emptyVm = viewModel()
        emptyVm.initialize(intent, resolver)
        advanceUntilIdle()
        assertEquals(ShareUploadPhase.NoSupportedMedia, emptyVm.state.value.phase)

        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(listOf(photo), 0)
        coEvery { uploadUseCase.canUpload() } returnsMany listOf(
            NotSetUpWithAServer,
            CannotUpload,
            UnableToCheck,
            CanUpload,
        )
        val vm = viewModel()
        vm.initialize(intent, resolver)
        advanceUntilIdle()
        assertEquals(ShareUploadPhase.NotSignedIn, vm.state.value.phase)

        vm.retry()
        advanceUntilIdle()
        assertEquals(ShareUploadPhase.UploadUnavailable(notAllowed = true), vm.state.value.phase)

        vm.retry()
        advanceUntilIdle()
        assertEquals(ShareUploadPhase.UploadUnavailable(notAllowed = false), vm.state.value.phase)

        vm.retry()
        advanceUntilIdle()
        assertTrue(vm.state.value.phase is ShareUploadPhase.Ready)

        coEvery { sharedUploadUseCase.stageAndEnqueue(any(), any()) } returns
            SharedUploadEnqueueResult(queuedCount = 0, failedCount = 1)
        vm.startUpload()
        advanceUntilIdle()
        assertEquals(ShareUploadPhase.Error, vm.state.value.phase)

        val events = mutableListOf<ShareUploadEvent>()
        val collectJob = launch { vm.events.collect(events::add) }
        runCurrent()
        vm.cancel()
        advanceUntilIdle()
        assertEquals(listOf(ShareUploadEvent.Dismiss), events)
        collectJob.cancel()
    }
}
