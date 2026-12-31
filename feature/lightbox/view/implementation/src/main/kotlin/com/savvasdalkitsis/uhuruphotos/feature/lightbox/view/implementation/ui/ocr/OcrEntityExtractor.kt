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
package com.savvasdalkitsis.uhuruphotos.feature.lightbox.view.implementation.ui.ocr

import java.util.Locale

enum class OcrEntityType {
    URL,
    EMAIL,
    PHONE,
}

data class OcrEntity(
    val type: OcrEntityType,
    val displayLabel: String,
    val actionUri: String,
)

object OcrEntityExtractor {

    private const val MAX_ENTITIES = 6
    private const val MAX_PHONE_SPACES = 3

    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val urlRegex = Regex("""(?:https?://|www\.)[^\s<>()]+""", RegexOption.IGNORE_CASE)
    private val phoneRegex =
        Regex("""(?<![\w/])(?:\+\d|\(\d{2,5}\)[ \t\-]?\d|\d)[\d \t\-()]{2,20}\d(?![\w/])""")
    private val isoDateRegex = Regex("""^\d{4}[-/]\d{2}[-/]\d{2}$""")
    private val dmyDateRegex = Regex("""^\d{2}[-/]\d{2}[-/]\d{4}$""")
    private val whitespaceRegex = Regex("""[ \t]+""")
    private val trailingPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')

    fun extract(text: String): List<OcrEntity> {
        if (text.isBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        val results = mutableListOf<OcrEntity>()
        extractUrls(text).forEach { addIfUnique(it, seen, results) }
        extractEmails(text).forEach { addIfUnique(it, seen, results) }
        extractPhones(text).forEach { addIfUnique(it, seen, results) }
        return results
    }

    private fun extractUrls(text: String): List<OcrEntity> =
        urlRegex.findAll(text).mapNotNull { match ->
            val cleaned = match.value.trimEnd(*trailingPunctuation)
            if (cleaned.length < 4) return@mapNotNull null
            val uri = if (cleaned.lowercase(Locale.US).startsWith("http")) cleaned else "https://$cleaned"
            val label = cleaned.removePrefix("https://").removePrefix("http://").take(28)
            OcrEntity(OcrEntityType.URL, label, uri)
        }.toList()

    private fun extractEmails(text: String): List<OcrEntity> =
        emailRegex.findAll(text).map { match ->
            val email = match.value.trimEnd(*trailingPunctuation)
            OcrEntity(OcrEntityType.EMAIL, email.take(28), "mailto:$email")
        }.toList()

    private fun extractPhones(text: String): List<OcrEntity> =
        phoneRegex.findAll(text).mapNotNull { match ->
            val raw = whitespaceRegex.replace(match.value.trim(), " ")
            if (!isPlausiblePhone(raw)) return@mapNotNull null
            val digits = raw.filter(Char::isDigit)
            val normalized = if (raw.startsWith("+")) "+$digits" else digits
            OcrEntity(OcrEntityType.PHONE, raw, "tel:$normalized")
        }.toList()

    private fun isPlausiblePhone(raw: String): Boolean {
        if (isoDateRegex.matches(raw) || dmyDateRegex.matches(raw)) return false
        val digits = raw.filter(Char::isDigit)
        if (digits.length !in 7..15) return false
        val spaceCount = raw.count { it == ' ' }
        if (spaceCount > MAX_PHONE_SPACES) return false
        return !isSpaceSeparatedScoreTable(raw, spaceCount)
    }

    private fun isSpaceSeparatedScoreTable(raw: String, spaceCount: Int): Boolean {
        if (spaceCount == 0) return false
        if (raw.startsWith("+") || '-' in raw || '(' in raw) return false
        val groups = raw.split(' ')
        return groups.size > 3 || groups.all { it.length <= 3 }
    }

    private fun addIfUnique(
        entity: OcrEntity,
        seen: MutableSet<String>,
        results: MutableList<OcrEntity>,
    ) {
        if (results.size >= MAX_ENTITIES) return
        if (seen.add(entity.actionUri.lowercase(Locale.US))) {
            results += entity
        }
    }
}
