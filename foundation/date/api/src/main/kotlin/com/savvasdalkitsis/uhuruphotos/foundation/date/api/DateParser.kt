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
package com.savvasdalkitsis.uhuruphotos.foundation.date.api

import com.savvasdalkitsis.uhuruphotos.foundation.date.api.module.DateModule.ParsingDateFormat
import com.savvasdalkitsis.uhuruphotos.foundation.date.api.module.DateModule.ParsingDateTimeFormat
import org.joda.time.DateTime
import org.joda.time.format.DateTimeFormatter
import javax.inject.Inject

class DateParser @Inject constructor(
    @ParsingDateFormat
    private val parsingDateFormat: DateTimeFormatter,
    @ParsingDateTimeFormat
    private val parsingDateTimeFormat: DateTimeFormatter,
) {

    fun parseDateOrTimeString(dateOrTime: String?) =
        parseDateString(dateOrTime) ?: parseDateTimeString(dateOrTime)

    fun parseDateString(date: String?) = parseString(date?.takeIf { TIME_SEPARATOR !in it }, parsingDateFormat)

    fun parseDateTimeString(date: String?) =
        parseString(date?.let(::normalizeDateTime), parsingDateTimeFormat)

    private fun normalizeDateTime(date: String): String? {
        if (date.length < BASE_LENGTH + 1 || date[DATE_END_INDEX] != TIME_SEPARATOR) return null
        val bodyEnd = timezoneStart(date) ?: return null
        if (bodyEnd == BASE_LENGTH && date.endsWith(UTC_SUFFIX)) return date
        if (bodyEnd == BASE_LENGTH) return date.substring(0, BASE_LENGTH) + UTC_SUFFIX
        if (!hasValidFractionalSeconds(date, bodyEnd)) return null
        return date.substring(0, BASE_LENGTH) + UTC_SUFFIX
    }

    private fun timezoneStart(date: String): Int? = when {
        date.endsWith(UTC_SUFFIX) -> date.length - 1
        hasColonOffset(date) -> date.length - COLON_OFFSET_LENGTH
        hasCompactOffset(date) -> date.length - COMPACT_OFFSET_LENGTH
        else -> null
    }

    private fun hasColonOffset(date: String): Boolean {
        val start = date.length - COLON_OFFSET_LENGTH
        return start >= BASE_LENGTH &&
            isSign(date[start]) &&
            date[start + 3] == ':' &&
            allDigits(date, start + 1, start + 3) &&
            allDigits(date, start + 4, date.length)
    }

    private fun hasCompactOffset(date: String): Boolean {
        val start = date.length - COMPACT_OFFSET_LENGTH
        return start >= BASE_LENGTH &&
            isSign(date[start]) &&
            allDigits(date, start + 1, date.length)
    }

    private fun hasValidFractionalSeconds(date: String, bodyEnd: Int): Boolean =
        bodyEnd > BASE_LENGTH + 1 &&
            date[BASE_LENGTH] == '.' &&
            allDigits(date, BASE_LENGTH + 1, bodyEnd)

    private fun isSign(char: Char): Boolean = char == '+' || char == '-'

    private fun allDigits(value: String, start: Int, end: Int): Boolean {
        for (i in start until end) {
            if (value[i] !in '0'..'9') return false
        }
        return start < end
    }

    private fun parseString(dateString: String?, parse: DateTimeFormatter): DateTime? = try {
        dateString?.let(parse::parseDateTime)
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val TIME_SEPARATOR = 'T'
        const val UTC_SUFFIX = 'Z'
        const val DATE_END_INDEX = 10
        const val BASE_LENGTH = 19
        const val COLON_OFFSET_LENGTH = 6
        const val COMPACT_OFFSET_LENGTH = 5
    }
}