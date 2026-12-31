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

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal object CopypartyPathEncoder {

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val INVALID_NAME_CHARS = Regex("""[\\/:*?"<>|\u0000]""")
    private val THUMBNAIL_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff",
        "mp4", "mov", "mkv", "webm", "avi", "m4v", "3gp",
    )

    fun normalizeRelativePath(path: String): String =
        path.split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .joinToString("/")

    fun joinRelative(parent: String, child: String): String {
        val cleanParent = normalizeRelativePath(parent)
        val cleanChild = normalizeRelativePath(child)
        return when {
            cleanParent.isEmpty() -> cleanChild
            cleanChild.isEmpty() -> cleanParent
            else -> "$cleanParent/$cleanChild"
        }
    }

    fun parentOf(relativePath: String): String {
        val normalized = normalizeRelativePath(relativePath)
        val idx = normalized.lastIndexOf('/')
        return if (idx < 0) "" else normalized.substring(0, idx)
    }

    fun encodeFullPath(userRoot: String, relativePath: String, trailingSlash: Boolean): String {
        val rootSegments = userRoot.trim('/').split('/').filter { it.isNotEmpty() }
        val relSegments = normalizeRelativePath(relativePath).split('/').filter { it.isNotEmpty() }
        val encoded = (rootSegments + relSegments).joinToString("/") { encodeSegment(it) }
        val suffix = if (trailingSlash) "/" else ""
        return "/$encoded$suffix"
    }

    fun decodeHrefName(rawHref: String): String {
        val withoutQuery = rawHref.substringBefore('?').trimEnd('/')
        return runCatching {
            URLDecoder.decode(withoutQuery.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        }.getOrDefault(withoutQuery)
    }

    fun sanitizeSingleName(name: String): String =
        name.replace(INVALID_NAME_CHARS, "_").trim().trimStart('.')

    fun stripHtml(raw: String?): String? =
        raw?.replace(HTML_TAG_REGEX, "")?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }

    fun searchTokens(rawQuery: String): List<String> =
        rawQuery.trim()
            .split(Regex("\\s+"))
            .map { it.replace("\"", "").replace("*", "").trim() }
            .filter { it.isNotEmpty() }

    fun buildSearchQuery(rawQuery: String): String {
        val tokens = searchTokens(rawQuery)
        if (tokens.isEmpty()) return ""
        val pathQuery = tokens.joinToString(" and ") { token ->
            """(name like "*$token*" or path like "*$token*")"""
        }
        val filenameQuery = tokens.joinToString(" or ") { token ->
            """name like "*$token*""""
        }
        return "$pathQuery and ($filenameQuery)"
    }

    fun matchesEntryQuery(name: String, relativePath: String, tokens: List<String>): Boolean =
        tokens.isNotEmpty() &&
            tokens.all { relativePath.contains(it, ignoreCase = true) } &&
            tokens.any { name.contains(it, ignoreCase = true) }

    fun supportsThumbnail(extension: String): Boolean =
        extension.lowercase() in THUMBNAIL_EXTENSIONS

    private fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
