package com.aether.wallet.ui.components

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val idLocale = Locale("in", "ID")

    fun formatIdr(amount: Long, showPlus: Boolean = false): String {
        val abs = kotlin.math.abs(amount)
        val formatted = NumberFormat.getNumberInstance(idLocale).format(abs)
        return when {
            amount < 0 -> "-Rp $formatted"
            showPlus && amount > 0 -> "+Rp $formatted"
            else -> "Rp $formatted"
        }
    }

    fun formatSecondaryCurrency(amountIdr: Long, currency: String): String {
        return when (currency) {
            "USD" -> String.format(Locale.US, "≈ $%,.2f USD", amountIdr / 15_850.0)
            "SGD" -> String.format(Locale.US, "≈ S$%,.2f SGD", amountIdr / 11_800.0)
            "JPY" -> String.format(Locale.US, "≈ ¥%,.0f JPY", amountIdr / 104.0)
            else -> String.format(Locale.US, "≈ $%,.2f USD", amountIdr / 15_850.0)
        }
    }

    fun formatShortDate(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM · HH:mm", idLocale)
        return sdf.format(Date(timestampMillis))
    }

    fun formatUnlockDate(timestampMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", idLocale)
        return sdf.format(Date(timestampMillis))
    }

    fun formatCountdown(seconds: Long): String {
        val clamped = seconds.coerceAtLeast(0L)
        val mins = clamped / 60
        val secs = clamped % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
