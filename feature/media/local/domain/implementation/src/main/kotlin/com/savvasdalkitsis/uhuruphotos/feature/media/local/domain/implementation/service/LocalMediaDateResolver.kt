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
package com.savvasdalkitsis.uhuruphotos.feature.media.local.domain.implementation.service

import org.joda.time.LocalDateTime

internal object LocalMediaDateResolver {

    private const val MIN_VALID_SECONDS = 63_072_000L
    private const val MAX_VALID_SECONDS = 4_102_444_800L
    private const val MIN_VALID_MILLIS = 63_072_000_000L
    private const val MAX_VALID_MILLIS = 4_102_444_800_000L
    private const val MIN_FILENAME_EPOCH_MILLIS = 946_684_800_000L

    private val COMPACT_DATE_TIME = Regex(
        """(?:^|[^0-9])(20\d{2}|19[7-9]\d)(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])[_-]?([01]\d|2[0-3])([0-5]\d)([0-5]\d)(?:\d{1,3})?(?:[^0-9]|$)"""
    )
    private val DASH_DATE_TIME = Regex(
        """(?:^|[^0-9])(20\d{2}|19[7-9]\d)-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])[-_ ]([01]\d|2[0-3])[-_.:]([0-5]\d)[-_.:]([0-5]\d)(?:[^0-9]|$)"""
    )
    private val WHATSAPP_DATE = Regex(
        """(?:^|[^0-9])(20\d{2}|19[7-9]\d)(0[1-9]|1[0-2])(0[1-9]|[12]\d|3[01])-WA\d+"""
    )
    private val CAMSCANNER_DATE = Regex(
        """CamScanner[_-](0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])-(20\d{2}|19[7-9]\d)[_-]([01]\d|2[0-3])\.([0-5]\d)"""
    )
    private val EPOCH_MILLIS_NAME = Regex("""^(\d{13})\.[^.]+$""")

    fun resolveFromMediaStore(
        displayName: String,
        dateTaken: Long,
        dateModifiedSeconds: Long,
        dateAddedSeconds: Long,
    ): Long = normalizeMillis(dateTaken)
        ?: parseFilenameDateMillis(displayName)
        ?: earliestValidSeconds(dateModifiedSeconds, dateAddedSeconds)
        ?: fallbackMillis(dateTaken, dateModifiedSeconds, dateAddedSeconds)

    fun resolveWithExif(exifMillis: Long?, mediaStoreMillis: Long): Long =
        normalizeMillis(exifMillis) ?: mediaStoreMillis

    fun normalizeMillis(raw: Long?): Long? = when {
        raw == null || raw <= 0L -> null
        raw in MIN_VALID_SECONDS..MAX_VALID_SECONDS -> raw * 1000L
        raw in MIN_VALID_MILLIS..MAX_VALID_MILLIS -> raw
        else -> null
    }

    fun parseFilenameDateMillis(displayName: String): Long? =
        parseDateTimeMatch(COMPACT_DATE_TIME, displayName)
            ?: parseDateTimeMatch(DASH_DATE_TIME, displayName)
            ?: parseWhatsAppMatch(displayName)
            ?: parseCamScannerMatch(displayName)
            ?: parseEpochMillisMatch(displayName)

    private fun earliestValidSeconds(modifiedSeconds: Long, addedSeconds: Long): Long? {
        val modified = normalizeMillis(modifiedSeconds.takeIf { it > 0L }?.times(1000L))
        val added = normalizeMillis(addedSeconds.takeIf { it > 0L }?.times(1000L))
        return listOfNotNull(modified, added).minOrNull()
    }

    private fun fallbackMillis(dateTaken: Long, modifiedSeconds: Long, addedSeconds: Long): Long = when {
        dateTaken > 0L -> dateTaken
        modifiedSeconds > 0L -> modifiedSeconds * 1000L
        else -> addedSeconds * 1000L
    }

    private fun parseDateTimeMatch(regex: Regex, name: String): Long? =
        regex.find(name)?.groupValues?.let { g ->
            localMillis(g[1].toInt(), g[2].toInt(), g[3].toInt(), g[4].toInt(), g[5].toInt(), g[6].toInt())
        }

    private fun parseWhatsAppMatch(name: String): Long? =
        WHATSAPP_DATE.find(name)?.groupValues?.let { g ->
            localMillis(g[1].toInt(), g[2].toInt(), g[3].toInt(), 0, 0, 0)
        }

    private fun parseCamScannerMatch(name: String): Long? =
        CAMSCANNER_DATE.find(name)?.groupValues?.let { g ->
            localMillis(g[3].toInt(), g[1].toInt(), g[2].toInt(), g[4].toInt(), g[5].toInt(), 0)
        }

    private fun parseEpochMillisMatch(name: String): Long? =
        EPOCH_MILLIS_NAME.matchEntire(name)?.groupValues?.get(1)?.toLongOrNull()
            ?.takeIf { it in MIN_FILENAME_EPOCH_MILLIS..MAX_VALID_MILLIS }

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
    ): Long? = runCatching {
        LocalDateTime(year, month, day, hour, minute, second).toDateTime().millis
    }.getOrNull()
}
