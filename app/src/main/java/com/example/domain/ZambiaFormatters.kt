package com.example.domain

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ZambiaFormatters {
    val lusakaZone: ZoneId = ZoneId.of("Africa/Lusaka")
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val displayDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.US)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val timestampFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.US)

    fun todayLusakaDate(): String = LocalDate.now(lusakaZone).format(dateFormatter)

    fun nowLusakaTime(): String = LocalTime.now(lusakaZone).format(timeFormatter)

    fun formatDateForDisplay(isoDate: String): String {
        return try {
            LocalDate.parse(isoDate, dateFormatter).format(displayDateFormatter)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun formatUtcMillisInLusaka(utcMillis: Long): String {
        return try {
            Instant.ofEpochMilli(utcMillis)
                .atZone(lusakaZone)
                .format(timestampFormatter) + " CAT"
        } catch (_: Exception) {
            ""
        }
    }

    fun formatZmw(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(Locale.US)
        return "K${formatter.format(amount)}"
    }

    /**
     * Normalizes Zambian phone numbers to consistent international E.164 (+260XXXXXXXXX) format.
     * Returns null if invalid.
     */
    fun normalizeZambianPhone(raw: String): String? {
        val cleaned = raw.trim().replace(" ", "").replace("-", "")
        val digits = when {
            cleaned.startsWith("+260") -> cleaned.substring(4)
            cleaned.startsWith("260") && cleaned.length == 12 -> cleaned.substring(3)
            cleaned.startsWith("0") && cleaned.length == 10 -> cleaned.substring(1)
            else -> return null
        }
        if (digits.length != 9 || !digits.all { it.isDigit() }) return null
        // Zambian mobile prefixes typically start with 9 or 7 or 5
        if (digits.first() !in listOf('9', '7', '5', '2')) return null
        return "+260$digits"
    }

    fun isValidIsoDate(dateStr: String): Boolean {
        return try {
            LocalDate.parse(dateStr, dateFormatter)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isValidTime24h(timeStr: String): Boolean {
        return try {
            LocalTime.parse(timeStr, timeFormatter)
            true
        } catch (_: Exception) {
            false
        }
    }
}
