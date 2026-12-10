package com.aether.wallet.domain.engine

import java.security.SecureRandom
import java.util.Calendar
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Generates Luhn-valid virtual Ghost Card PANs and TOTP-style rotating dynamic CVVs
 * that refresh every 5 minutes to defeat static card skimming and credential stuffing.
 */
object CardGenerator {

    private val secureRandom = SecureRandom()
    private const val ROTATION_WINDOW_SECONDS = 300L // 5 minutes

    fun generateLuhnPan(binPrefix: String = "539088"): String {
        val digits = StringBuilder(binPrefix)
        while (digits.length < 15) {
            digits.append(secureRandom.nextInt(10))
        }
        val checkDigit = computeLuhnCheckDigit(digits.toString())
        digits.append(checkDigit)
        return digits.toString()
    }

    fun computeLuhnCheckDigit(partial15: String): Int {
        var sum = 0
        val reversed = partial15.reversed()
        for (i in reversed.indices) {
            var d = reversed[i].digitToInt()
            if (i % 2 == 0) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
        }
        return (10 - (sum % 10)) % 10
    }

    fun isValidLuhn(pan: String): Boolean {
        val clean = pan.filter { it.isDigit() }
        if (clean.length < 13) return false
        val body = clean.dropLast(1)
        val expected = computeLuhnCheckDigit(body)
        return clean.last().digitToInt() == expected
    }

    fun generateExpiry(yearsAhead: Int = 3): String {
        val cal = Calendar.getInstance()
        val month = (cal.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
        val year = ((cal.get(Calendar.YEAR) + yearsAhead) % 100).toString().padStart(2, '0')
        return "$month/$year"
    }

    fun generateCvvSeed(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Returns Pair(3-digit rotating CVV, seconds remaining before next rotation).
     */
    fun computeRotatingCvv(seedHex: String, nowMillis: Long = System.currentTimeMillis()): Pair<String, Int> {
        val epochSec = nowMillis / 1000L
        val step = epochSec / ROTATION_WINDOW_SECONDS
        val remaining = (ROTATION_WINDOW_SECONDS - (epochSec % ROTATION_WINDOW_SECONDS)).toInt()

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(seedHex.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(step.toString().toByteArray(Charsets.UTF_8))
        val offset = digest.last().toInt() and 0x0F
        val binary = ((digest[offset].toInt() and 0x7F) shl 24) or
            ((digest[offset + 1].toInt() and 0xFF) shl 16) or
            ((digest[offset + 2].toInt() and 0xFF) shl 8) or
            (digest[offset + 3].toInt() and 0xFF)
        val cvv = (binary % 1000).toString().padStart(3, '0')
        return cvv to remaining
    }

    fun formatPan(pan: String, masked: Boolean): String {
        val clean = pan.filter { it.isDigit() }
        if (clean.length != 16) return pan
        return if (masked) {
            "••••  ••••  ••••  ${clean.takeLast(4)}"
        } else {
            clean.chunked(4).joinToString("  ")
        }
    }
}
