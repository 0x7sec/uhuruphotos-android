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
package com.savvasdalkitsis.uhuruphotos.feature.files.domain.implementation.service

import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FileEntryModel
import com.savvasdalkitsis.uhuruphotos.feature.files.domain.api.model.FilesDirectoryModel

internal class CopypartyFolderSearcher(
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private data class CacheEntry(
        val userRoot: String,
        val fetchedAtMillis: Long,
        val folders: List<FileEntryModel>,
    )

    @Volatile
    private var cache: CacheEntry? = null

    fun invalidate() {
        cache = null
    }

    fun findMatchingFolders(
        userRoot: String,
        tokens: List<String>,
        hitRelativePaths: List<String>,
        listDir: (String) -> FilesDirectoryModel,
    ): List<FileEntryModel> {
        if (tokens.isEmpty()) return emptyList()
        val byPath = linkedMapOf<String, FileEntryModel>()
        for (folder in loadFolders(userRoot, listDir)) {
            if (CopypartyPathEncoder.matchesEntryQuery(folder.name, folder.relativePath, tokens)) {
                byPath[folder.relativePath] = folder
            }
        }
        for (ancestor in extractMatchingAncestors(userRoot, hitRelativePaths, tokens)) {
            byPath.putIfAbsent(ancestor.relativePath, ancestor)
        }
        return byPath.values.toList()
    }

    private fun loadFolders(
        userRoot: String,
        listDir: (String) -> FilesDirectoryModel,
    ): List<FileEntryModel> {
        val now = nowMillis()
        val cached = cache
        if (cached != null && cached.userRoot == userRoot && now - cached.fetchedAtMillis < CACHE_TTL_MILLIS) {
            return cached.folders
        }
        val rootDirs = runCatching { listDir("").entries.filter { it.isDirectory } }.getOrNull()
            ?: return emptyList()
        val crawled = crawlRemainingFolders(rootDirs, listDir)
        cache = CacheEntry(userRoot, now, crawled)
        return crawled
    }

    private fun crawlRemainingFolders(
        rootDirs: List<FileEntryModel>,
        listDir: (String) -> FilesDirectoryModel,
    ): List<FileEntryModel> {
        val collected = mutableListOf<FileEntryModel>()
        val visited = hashSetOf("")
        val queue = ArrayDeque<Pair<String, Int>>()
        enqueueDirs(rootDirs, depth = 1, visited = visited, collected = collected, queue = queue)
        var calls = 1
        while (queue.isNotEmpty() && calls < MAX_DIRS) {
            val (path, depth) = queue.removeFirst()
            calls++
            val dirs = runCatching { listDir(path).entries.filter { it.isDirectory } }
                .getOrDefault(emptyList())
            enqueueDirs(dirs, depth = depth + 1, visited = visited, collected = collected, queue = queue)
        }
        return collected
    }

    private fun enqueueDirs(
        dirs: List<FileEntryModel>,
        depth: Int,
        visited: MutableSet<String>,
        collected: MutableList<FileEntryModel>,
        queue: ArrayDeque<Pair<String, Int>>,
    ) {
        for (dir in dirs) {
            if (visited.add(dir.relativePath)) {
                collected += dir
                if (depth < MAX_DEPTH) {
                    queue.add(dir.relativePath to depth)
                }
            }
        }
    }

    private fun extractMatchingAncestors(
        userRoot: String,
        hitRelativePaths: List<String>,
        tokens: List<String>,
    ): List<FileEntryModel> {
        val ancestors = linkedMapOf<String, FileEntryModel>()
        for (relativePath in hitRelativePaths) {
            var parent = CopypartyPathEncoder.parentOf(relativePath)
            while (parent.isNotEmpty()) {
                val name = parent.substringAfterLast('/')
                if (CopypartyPathEncoder.matchesEntryQuery(name, parent, tokens)) {
                    ancestors.putIfAbsent(parent, syntheticFolder(userRoot, parent, name))
                }
                parent = CopypartyPathEncoder.parentOf(parent)
            }
        }
        return ancestors.values.toList()
    }

    private fun syntheticFolder(userRoot: String, relativePath: String, name: String) = FileEntryModel(
        name = name,
        relativePath = relativePath,
        downloadPath = CopypartyPathEncoder.encodeFullPath(userRoot, relativePath, trailingSlash = true),
        thumbnailUrl = null,
        isDirectory = true,
        sizeBytes = 0L,
        modifiedEpochSeconds = 0L,
        extension = "",
        itemCount = null,
    )

    private companion object {
        const val CACHE_TTL_MILLIS = 10_000L
        const val MAX_DIRS = 50
        const val MAX_DEPTH = 5
    }
}
