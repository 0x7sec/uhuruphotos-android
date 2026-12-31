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
import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.avatar.domain.api.usecase.AvatarUseCase
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.AvatarState
import com.savvasdalkitsis.uhuruphotos.feature.avatar.view.api.ui.state.ServerKindState
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileEntryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesDirectoryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.usecase.FilesUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.SharedUploadEnqueueResult
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CanUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.CannotUpload
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.NotSetUpWithAServer
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.model.UploadCapability.UnableToCheck
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.SharedUploadUseCase
import com.savvasdalkitsis.uhuruphotos.feature.upload.domain.api.usecase.UploadUseCase
import io.mockk.coEvery
import io.mockk.coVerify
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShareUploadViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val parser: SharedIntentParser = mockk()
    private val uploadUseCase: UploadUseCase = mockk()
    private val sharedUploadUseCase: SharedUploadUseCase = mockk()
    private val filesUseCase: FilesUseCase = mockk()
    private val avatar = AvatarState(userFullName = "Mukhlas", serverKind = ServerKindState.LOCAL)
    private val avatarUseCase = AvatarUseCase { flowOf(avatar) }
    private val resolver: ContentResolver = mockk()
    private val intent: Intent = mockk()
    private val photo = SharedPreviewItem("content://1", "a.jpg", "image/jpeg", 1024L, false, isMedia = true)
    private val video = SharedPreviewItem("content://2", "b.mp4", "video/mp4", 4096L, true, isMedia = true)
    private val pdf = SharedPreviewItem("content://3", "tax.pdf", "application/pdf", 2048L, false, isMedia = false)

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
        filesUseCase = filesUseCase,
        avatarUseCase = avatarUseCase,
    ).apply { ioDispatcher = dispatcher }

    @Test
    fun `routes media-only shares exclusively to LibrePhotos feed`() = runTest(dispatcher) {
        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(listOf(photo, video), skippedCount = 0)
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
        assertFalse(ready.hasOtherFiles)
        vm.removeItem(photo.uri)
        vm.startUpload()
        advanceUntilIdle()

        assertEquals(listOf(ShareUploadEvent.Queued(1, 0)), events)
        coVerify(exactly = 0) { filesUseCase.enqueueUploads(any(), any(), any()) }
        collectJob.cancel()
    }

    @Test
    fun `browses and creates UP Files folders and uploads non-media file to selected folder`() = runTest(dispatcher) {
        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(listOf(pdf), skippedCount = 0)
        coEvery { filesUseCase.checkStatus() } returns FilesStatusModel.Available("alice", "/files", "/files/u/alice")
        val docsFolder = FileEntryModel("Docs", "Docs", "/files/u/alice/Docs/", null, true, 0L, 0L, "", 2)
        val fileEntry = FileEntryModel("old.pdf", "old.pdf", "/files/u/alice/old.pdf", null, false, 100L, 0L, "pdf")
        coEvery { filesUseCase.listDirectory("/files/u/alice", "") } returns Ok(
            FilesDirectoryModel("", listOf(docsFolder, fileEntry), null, true, true, true)
        )
        coEvery { filesUseCase.listDirectory("/files/u/alice", "Docs") } returns Ok(
            FilesDirectoryModel("Docs", emptyList(), null, true, true, true)
        )
        coEvery { filesUseCase.createFolder("/files/u/alice", "Docs", "Tax") } returns Ok(Unit)
        coEvery { filesUseCase.listDirectory("/files/u/alice", "Docs/Tax") } returns Ok(
            FilesDirectoryModel("Docs/Tax", emptyList(), null, true, true, true)
        )
        coEvery { filesUseCase.enqueueUploads("/files/u/alice", "Docs/Tax", listOf(pdf.uri)) } returns Ok(1)

        val vm = viewModel()
        val events = mutableListOf<ShareUploadEvent>()
        val collectJob = launch { vm.events.collect(events::add) }

        vm.initialize(intent, resolver)
        advanceUntilIdle()

        assertTrue((vm.state.value.phase as ShareUploadPhase.Ready).isFilesOnly)

        vm.openFolderPicker()
        advanceUntilIdle()
        assertTrue(vm.state.value.folderPicker.isOpen)
        assertEquals(listOf("Docs"), vm.state.value.folderPicker.folders.map { it.name })

        vm.browseFolder("Docs")
        advanceUntilIdle()
        vm.createFolder("Tax")
        advanceUntilIdle()
        assertEquals("Docs/Tax", vm.state.value.folderPicker.currentPath)

        vm.confirmSelectedFolder()
        assertFalse(vm.state.value.folderPicker.isOpen)
        assertEquals("Docs/Tax", (vm.state.value.phase as ShareUploadPhase.Ready).filesDestinationPath)

        vm.startUpload()
        advanceUntilIdle()

        assertEquals(listOf(ShareUploadEvent.Queued(1, 0)), events)
        coVerify { filesUseCase.enqueueUploads("/files/u/alice", "Docs/Tax", listOf(pdf.uri)) }
        collectJob.cancel()
    }

    @Test
    fun `splits mixed shares so images go to LibrePhotos feed and other files go to UP Files`() = runTest(dispatcher) {
        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(listOf(photo, pdf), skippedCount = 0)
        coEvery { uploadUseCase.canUpload() } returns CanUpload
        coEvery { filesUseCase.checkStatus() } returns FilesStatusModel.Available("alice", "/files", "/files/u/alice")
        coEvery { sharedUploadUseCase.stageAndEnqueue(any(), any()) } returns SharedUploadEnqueueResult(1, 0)
        coEvery { filesUseCase.enqueueUploads("/files/u/alice", "", listOf(pdf.uri)) } returns Ok(1)

        val vm = viewModel()
        val events = mutableListOf<ShareUploadEvent>()
        val collectJob = launch { vm.events.collect(events::add) }

        vm.initialize(intent, resolver)
        advanceUntilIdle()

        vm.startUpload()
        advanceUntilIdle()

        assertEquals(listOf(ShareUploadEvent.Queued(2, 0)), events)
        coVerify { sharedUploadUseCase.stageAndEnqueue(match { it.size == 1 && it.first().uri == photo.uri }, any()) }
        coVerify { filesUseCase.enqueueUploads("/files/u/alice", "", listOf(pdf.uri)) }
        collectJob.cancel()
    }

    @Test
    fun `handles empty, unavailable, files unavailable, error, and cancel states`() = runTest(dispatcher) {
        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(emptyList(), 0)
        val emptyVm = viewModel()
        emptyVm.initialize(intent, resolver)
        advanceUntilIdle()
        assertEquals(ShareUploadPhase.NoSupportedMedia, emptyVm.state.value.phase)

        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(listOf(pdf), 0)
        coEvery { filesUseCase.checkStatus() } returns FilesStatusModel.Unavailable
        val filesOffVm = viewModel()
        filesOffVm.initialize(intent, resolver)
        advanceUntilIdle()
        assertEquals(ShareUploadPhase.FilesUnavailable, filesOffVm.state.value.phase)

        every { parser.parse(intent, resolver) } returns ParsedSharedMedia(listOf(photo), 0)
        coEvery { uploadUseCase.canUpload() } returnsMany listOf(NotSetUpWithAServer, CannotUpload, UnableToCheck, CanUpload)
        val vm = viewModel()
        vm.initialize(intent, resolver)
        advanceUntilIdle()
        assertEquals(ShareUploadPhase.NotSignedIn, vm.state.value.phase)
        vm.retry(); advanceUntilIdle()
        assertEquals(ShareUploadPhase.UploadUnavailable(notAllowed = true), vm.state.value.phase)
        vm.retry(); advanceUntilIdle()
        assertEquals(ShareUploadPhase.UploadUnavailable(notAllowed = false), vm.state.value.phase)
        vm.retry(); advanceUntilIdle()
        assertTrue(vm.state.value.phase is ShareUploadPhase.Ready)

        coEvery { sharedUploadUseCase.stageAndEnqueue(any(), any()) } returns SharedUploadEnqueueResult(0, 1)
        vm.startUpload(); advanceUntilIdle()
        assertEquals(ShareUploadPhase.Error, vm.state.value.phase)

        val events = mutableListOf<ShareUploadEvent>()
        val collectJob = launch { vm.events.collect(events::add) }
        runCurrent()
        vm.cancel(); advanceUntilIdle()
        assertEquals(listOf(ShareUploadEvent.Dismiss), events)
        collectJob.cancel()
    }
}
