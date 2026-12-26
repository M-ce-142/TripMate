package com.example.data

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object Formatters {
    private val indianLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    fun formatInr(paise: Long, showSign: Boolean = false, trimZeroDecimals: Boolean = true): String {
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remPaise = absPaise % 100

        val formattedWhole = formatIndianInteger(rupees)
        val valueStr = if (trimZeroDecimals && remPaise == 0L) {
            "₹$formattedWhole"
        } else {
            "₹$formattedWhole.${remPaise.toString().padStart(2, '0')}"
        }

        return when {
            isNegative -> "-$valueStr"
            showSign && paise > 0 -> "+$valueStr"
            else -> valueStr
        }
    }

    private fun formatIndianInteger(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.takeLast(3)
        val rest = str.dropLast(3)
        val groups = mutableListOf<String>()
        var idx = rest.length
        while (idx > 0) {
            val start = (idx - 2).coerceAtLeast(0)
            groups.add(rest.substring(start, idx))
            idx = start
        }
        return groups.reversed().joinToString(",") + "," + lastThree
    }

    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("₹", "")
        if (cleaned.isEmpty()) return null
        val doubleVal = cleaned.toDoubleOrNull() ?: return null
        if (doubleVal <= 0.0 || doubleVal.isNaN() || doubleVal.isInfinite()) return null
        return (doubleVal * 100.0).roundToLong()
    }

    fun paiseToInputString(paise: Long): String {
        if (paise <= 0L) return ""
        val rupees = paise / 100
        val rem = paise % 100
        return if (rem == 0L) {
            rupees.toString()
        } else {
            val df = DecimalFormat("0.##", DecimalFormatSymbols(Locale.US))
            df.format(paise / 100.0)
        }
    }

    fun formatShortDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatFullDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatMonthYear(millis: Long): String {
        val sdf = SimpleDateFormat("MMMM yyyy", indianLocale)
        return sdf.format(Date(millis))
    }

    fun formatDateBucket(millis: Long): String {
        val today = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val sameYear = today.get(Calendar.YEAR) == target.get(Calendar.YEAR)
        return when {
            sameYear && today.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> "Today"
            sameYear && today.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday"
            else -> formatFullDate(millis)
        }
    }

    fun initials(name: String): String {
        val parts = name.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> (parts[0].take(1) + parts.last().take(1)).uppercase(Locale.getDefault())
        }
    }
}
