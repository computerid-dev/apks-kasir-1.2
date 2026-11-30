package com.example.services

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val indonesiaLocale = Locale.forLanguageTag("id-ID")
    private val currencyFormat = NumberFormat.getNumberInstance(indonesiaLocale).apply {
        maximumFractionDigits = 0
    }

    fun rupiah(amount: Long): String {
        val prefix = if (amount < 0) "-Rp " else "Rp "
        return prefix + currencyFormat.format(kotlin.math.abs(amount))
    }

    fun compactRupiah(amount: Long): String {
        val abs = kotlin.math.abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            abs >= 1_000_000_000L -> String.format(indonesiaLocale, "%sRp %.1f M", sign, abs / 1_000_000_000.0)
            abs >= 1_000_000L -> String.format(indonesiaLocale, "%sRp %.1f jt", sign, abs / 1_000_000.0)
            abs >= 1_000L -> String.format(indonesiaLocale, "%sRp %.0f rb", sign, abs / 1_000.0)
            else -> rupiah(amount)
        }
    }

    fun dateTime(timestamp: Long): String {
        if (timestamp <= 0L) return "-"
        return SimpleDateFormat("dd MMM yyyy, HH:mm", indonesiaLocale).format(Date(timestamp))
    }

    fun shortDate(timestamp: Long): String {
        return SimpleDateFormat("dd MMM", indonesiaLocale).format(Date(timestamp))
    }

    fun timeOnly(timestamp: Long): String {
        return SimpleDateFormat("HH:mm", indonesiaLocale).format(Date(timestamp))
    }

    fun fileTimestamp(): String {
        return SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
    }
}
