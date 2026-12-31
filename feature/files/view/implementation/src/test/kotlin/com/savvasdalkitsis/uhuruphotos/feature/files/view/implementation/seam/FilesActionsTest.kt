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
package com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam

import android.content.Context
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileEntryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileSortOrder
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileUploadTaskModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileUploadTaskStatus
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesDirectoryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesStatusModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.usecase.FilesUseCase
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ChangeSortOrder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ConfirmDelete
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ConfirmRename
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.CreateFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.DownloadFile
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.FilesAction
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.Load
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.NavigateUp
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenFile
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenFolder
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenInBrowser
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.OpenServerSetup
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.Refresh
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ShareFile
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleSearch
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.ToggleViewMode
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.UpdateSearchQuery
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.UploadUris
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.seam.actions.parentPath
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesAvailabilityState
import com.savvasdalkitsis.uhuruphotos.feature.files.view.implementation.ui.state.FilesState
import com.savvasdalkitsis.uhuruphotos.feature.server.view.api.navigation.ServerNavigationRoute
import com.savvasdalkitsis.uhuruphotos.foundation.navigation.api.Navigator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import usecase.ToasterUseCase
import java.io.File

class FilesActionsTest {

    private val filesUseCase: FilesUseCase = mockk(relaxed = true)
    private val toaster: ToasterUseCase = mockk(relaxed = true)
    private val navigator: Navigator = mockk(relaxed = true)
    private val appContext: Context = mockk(relaxed = true)
    private lateinit var actionsContext: FilesActionsContext

    private val folderEntry = FileEntryModel(
        name = "Docs", relativePath = "Docs", downloadPath = "/files/u/alice/Docs/",
        thumbnailUrl = null, isDirectory = true, sizeBytes = 0L,
        modifiedEpochSeconds = 1_700_000_000L, extension = "", itemCount = 3,
    )
    private val fileEntry = FileEntryModel(
        name = "notes.txt", relativePath = "notes.txt", downloadPath = "/files/u/alice/notes.txt",
        thumbnailUrl = null, isDirectory = false, sizeBytes = 2048L,
        modifiedEpochSeconds = 1_700_050_000L, extension = "txt",
    )
    private val rootDir = FilesDirectoryModel(
        relativePath = "", entries = listOf(fileEntry, folderEntry), storageSummary = "10 GB free",
        canWrite = true, canMove = true, canDelete = true,
    )

    @Before
    fun setUp() {
        actionsContext = spyk(FilesActionsContext(filesUseCase, toaster, navigator, appContext))
        every { filesUseCase.observeActiveUploads() } returns emptyFlow()
        every { filesUseCase.observeUploadsCompleted() } returns emptyFlow()
    }

    private suspend fun reduce(initial: FilesState, action: FilesAction): FilesState {
        val mutations = with(action) { actionsContext.handle(initial) }.toList()
        return mutations.fold(initial) { acc, mutation -> mutation.reduce(acc) }
    }

    @Test
    fun `Load populates directory when server is available and maps active uploads`() = runTest {
        coEvery { filesUseCase.checkStatus() } returns FilesStatusModel.Available("alice", "/files/", "/files/u/alice/")
        coEvery { filesUseCase.listDirectory("/files/u/alice/", "") } returns Ok(rootDir)
        every { filesUseCase.observeActiveUploads() } returns flowOf(
            listOf(FileUploadTaskModel("1", "a.pdf", "", 0.5f, FileUploadTaskStatus.UPLOADING))
        )

        val state = reduce(FilesState(searchActive = true, searchQuery = "old"), Load)

        assertEquals(FilesAvailabilityState.AVAILABLE, state.availability)
        assertEquals("/files/u/alice/", state.userRoot)
        assertEquals(listOf("Docs", "notes.txt"), state.entries.map { it.name })
        assertEquals(1, state.activeUploads.size)
        assertTrue(state.canWrite)
        assertFalse(state.searchActive)
        assertEquals("", state.searchQuery)
    }

    @Test
    fun `Load maps unavailable, unauthenticated, and offline states`() = runTest {
        coEvery { filesUseCase.checkStatus() } returns FilesStatusModel.Unavailable
        assertEquals(FilesAvailabilityState.UNAVAILABLE, reduce(FilesState(), Load).availability)

        coEvery { filesUseCase.checkStatus() } returns FilesStatusModel.Unauthenticated
        assertEquals(FilesAvailabilityState.UNAUTHENTICATED, reduce(FilesState(), Load).availability)

        coEvery { filesUseCase.checkStatus() } returns FilesStatusModel.Offline
        assertEquals(FilesAvailabilityState.OFFLINE, reduce(FilesState(), Load).availability)
    }

    @Test
    fun `OpenFolder and NavigateUp traverse directories and exit search`() = runTest {
        val subDir = rootDir.copy(relativePath = "Docs/Work")
        coEvery { filesUseCase.listDirectory("/files/u/alice/", "Docs/Work") } returns Ok(subDir)
        coEvery { filesUseCase.listDirectory("/files/u/alice/", "Docs") } returns Ok(rootDir.copy(relativePath = "Docs"))

        val base = FilesState(availability = FilesAvailabilityState.AVAILABLE, userRoot = "/files/u/alice/")
        val opened = reduce(base, OpenFolder("Docs/Work"))
        assertEquals("Docs/Work", opened.currentPath)

        val up = reduce(opened, NavigateUp)
        assertEquals("Docs", up.currentPath)

        val exitedSearch = reduce(up.copy(searchActive = true, searchQuery = "ab"), NavigateUp)
        assertFalse(exitedSearch.searchActive)
        assertEquals("", exitedSearch.searchQuery)
        assertEquals("", parentPath("Docs"))
        assertEquals("Docs", parentPath("Docs/Work"))
    }

    @Test
    fun `ToggleSearch, UpdateSearchQuery, ChangeSortOrder, ToggleViewMode, and Refresh work`() = runTest {
        coEvery { filesUseCase.search("/files/u/alice/", "note") } returns Ok(listOf(fileEntry))
        coEvery { filesUseCase.listDirectory("/files/u/alice/", "") } returns Ok(rootDir)
        val base = FilesState(
            availability = FilesAvailabilityState.AVAILABLE,
            userRoot = "/files/u/alice/",
            entries = FilesStateMapper.toItemStates(listOf(fileEntry, folderEntry), FileSortOrder.NAME_ASC),
        )

        val searching = reduce(base, ToggleSearch(true))
        assertTrue(searching.searchActive)
        val results = reduce(searching, UpdateSearchQuery("note"))
        assertEquals(listOf("notes.txt"), results.entries.map { it.name })

        val refreshedSearch = reduce(results, Refresh)
        assertEquals(listOf("notes.txt"), refreshedSearch.entries.map { it.name })

        val sorted = reduce(base, ChangeSortOrder(FileSortOrder.SIZE_DESC))
        assertEquals(FileSortOrder.SIZE_DESC, sorted.sortOrder)
        val toggled = reduce(sorted, ToggleViewMode)
        assertTrue(toggled.isGridView)
    }

    @Test
    fun `CreateFolder, ConfirmRename, ConfirmDelete, and UploadUris call useCase and reload`() = runTest {
        coEvery { filesUseCase.createFolder("/files/u/alice/", "", "Photos") } returns Ok(Unit)
        coEvery { filesUseCase.rename("/files/u/alice/", any(), "renamed.txt") } returns Ok(Unit)
        coEvery { filesUseCase.delete("/files/u/alice/", any()) } returns Ok(Unit)
        coEvery { filesUseCase.enqueueUploads("/files/u/alice/", "", listOf("content://1")) } returns Ok(1)
        coEvery { filesUseCase.listDirectory("/files/u/alice/", "") } returns Ok(rootDir)
        val base = FilesState(availability = FilesAvailabilityState.AVAILABLE, userRoot = "/files/u/alice/")
        val itemState = FilesStateMapper.toItemStates(listOf(fileEntry), FileSortOrder.NAME_ASC).first()

        reduce(base, CreateFolder("Photos"))
        reduce(base, ConfirmRename(itemState, "renamed.txt"))
        reduce(base, ConfirmDelete(itemState))
        reduce(base, UploadUris(listOf("content://1")))

        coVerify { filesUseCase.createFolder("/files/u/alice/", "", "Photos") }
        coVerify { filesUseCase.rename("/files/u/alice/", any(), "renamed.txt") }
        coVerify { filesUseCase.delete("/files/u/alice/", any()) }
        coVerify { filesUseCase.enqueueUploads("/files/u/alice/", "", listOf("content://1")) }
        verify { toaster.show(any()) }
    }

    @Test
    fun `OpenFile, ShareFile, DownloadFile, OpenInBrowser, and OpenServerSetup handle success and errors`() = runTest {
        val tempFile = File("notes.txt")
        val itemState = FilesStateMapper.toItemStates(listOf(fileEntry), FileSortOrder.NAME_ASC).first()
        val base = FilesState(availability = FilesAvailabilityState.AVAILABLE, userRoot = "/files/u/alice/")
        coEvery { filesUseCase.downloadToCache(any()) } returns Ok(tempFile)
        coEvery { filesUseCase.saveToDownloads(any()) } returns Ok("notes.txt")
        coEvery { filesUseCase.buildBrowserUrl("/files/u/alice/", "") } returns "https://host/files/u/alice/"
        every { actionsContext.openFileExternally(tempFile, "txt") } returns true
        every { actionsContext.shareFileExternally(tempFile, "txt") } returns true
        every { actionsContext.openUrlInBrowser("https://host/files/u/alice/") } returns true

        reduce(base, OpenFile(itemState))
        reduce(base, ShareFile(itemState))
        reduce(base, DownloadFile(itemState))
        reduce(base, OpenInBrowser)
        reduce(base, OpenServerSetup)

        verify { actionsContext.openFileExternally(tempFile, "txt") }
        verify { actionsContext.shareFileExternally(tempFile, "txt") }
        verify { actionsContext.openUrlInBrowser("https://host/files/u/alice/") }
        verify { navigator.navigateTo(ServerNavigationRoute) }

        coEvery { filesUseCase.saveToDownloads(any()) } returns Err(RuntimeException("fail"))
        reduce(base, DownloadFile(itemState))
        verify(atLeast = 2) { toaster.show(any()) }
    }

    @Test
    fun `FilesStateMapper formats sizes and sorts by date and size`() {
        assertEquals("0 B", FilesStateMapper.formatSize(0))
        assertEquals("512 B", FilesStateMapper.formatSize(512))
        assertEquals("2.0 KB", FilesStateMapper.formatSize(2048))
        assertEquals("", FilesStateMapper.formatTimestamp(0))

        val items = FilesStateMapper.toItemStates(listOf(fileEntry, folderEntry), FileSortOrder.DATE_DESC)
        assertEquals(listOf("Docs", "notes.txt"), items.map { it.name })
        val bySize = FilesStateMapper.sortItemStates(items, FileSortOrder.SIZE_DESC)
        assertEquals(listOf("Docs", "notes.txt"), bySize.map { it.name })
    }

    @Test
    fun `UpdateSearchQuery preserves trailing space and still searches after clearing query`() = runTest {
        coEvery { filesUseCase.listDirectory("/files/u/alice/", "") } returns Ok(rootDir)
        coEvery { filesUseCase.search("/files/u/alice/", "note") } returns Ok(listOf(fileEntry))
        coEvery { filesUseCase.search("/files/u/alice/", "doc") } returns Ok(listOf(folderEntry))
        val base = FilesState(availability = FilesAvailabilityState.AVAILABLE, userRoot = "/files/u/alice/")

        val opened = reduce(base, ToggleSearch(true))
        val first = reduce(opened, UpdateSearchQuery("note "))
        assertEquals("note ", first.searchQuery)
        assertEquals(listOf("notes.txt"), first.entries.map { it.name })

        val cleared = reduce(first, UpdateSearchQuery(""))
        assertTrue(cleared.searchActive)
        val second = reduce(cleared, UpdateSearchQuery("doc"))
        assertEquals(listOf("Docs"), second.entries.map { it.name })
        assertFalse(second.isRefreshing)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `slow initial directory load does not overwrite newer search results`() = runTest {
        val slowDirectory = CompletableDeferred<com.github.michaelbull.result.Result<FilesDirectoryModel, Throwable>>()
        coEvery { filesUseCase.checkStatus() } returns FilesStatusModel.Available("alice", "/files/", "/files/u/alice/")
        coEvery { filesUseCase.listDirectory("/files/u/alice/", "") } coAnswers { slowDirectory.await() }
        coEvery { filesUseCase.search("/files/u/alice/", "note") } returns Ok(listOf(fileEntry))

        val loadJob = async { with(Load) { actionsContext.handle(FilesState()) }.toList() }
        runCurrent()
        val searching = FilesState(
            availability = FilesAvailabilityState.AVAILABLE,
            userRoot = "/files/u/alice/",
            searchActive = true,
        )
        val searched = with(UpdateSearchQuery("note")) { actionsContext.handle(searching) }.toList()
            .fold(searching) { state, mutation -> mutation.reduce(state) }
        slowDirectory.complete(Ok(rootDir))

        val finalState = loadJob.await().fold(searched) { state, mutation -> mutation.reduce(state) }

        assertEquals(listOf("notes.txt"), finalState.entries.map { it.name })
        assertTrue(finalState.searchActive)
        assertEquals("note", finalState.searchQuery)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `stale search response is ignored after a newer query completes`() = runTest {
        val slowFirst = CompletableDeferred<com.github.michaelbull.result.Result<List<FileEntryModel>, Throwable>>()
        coEvery { filesUseCase.search("/files/u/alice/", "ol") } coAnswers { slowFirst.await() }
        coEvery { filesUseCase.search("/files/u/alice/", "old") } returns Ok(listOf(fileEntry))
        val searching = FilesState(
            availability = FilesAvailabilityState.AVAILABLE,
            userRoot = "/files/u/alice/",
            searchActive = true,
        )
        actionsContext.activeSearching = true

        val firstJob = async { with(UpdateSearchQuery("ol")) { actionsContext.handle(searching) }.toList() }
        runCurrent()
        val secondMutations = with(UpdateSearchQuery("old")) { actionsContext.handle(searching) }.toList()
        slowFirst.complete(Ok(listOf(folderEntry)))
        val firstMutations = firstJob.await()

        val afterSecond = secondMutations.fold(searching) { acc, m -> m.reduce(acc) }
        val afterLateFirst = firstMutations.filterIsInstance<FilesMutation.ShowSearchResults>()
            .fold(afterSecond) { acc, m -> m.reduce(acc) }

        assertEquals(listOf("notes.txt"), afterLateFirst.entries.map { it.name })
    }
}
