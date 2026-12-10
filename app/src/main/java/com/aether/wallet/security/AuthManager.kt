package com.aether.wallet.security

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure PBKDF2-HMAC-SHA256 password/PIN derivation with constant-time verification.
 */
object PinCrypto {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 32

    fun generateSalt(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun deriveHash(pin: String, saltBase64: String): String {
        val salt = Base64.getDecoder().decode(saltBase64)
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val skf = SecretKeyFactory.getInstance(ALGORITHM)
        val derived = skf.generateSecret(spec).encoded
        spec.clearPassword()
        return Base64.getEncoder().encodeToString(derived)
    }

    fun verifyConstantTime(pin: String, saltBase64: String, expectedHashBase64: String): Boolean {
        val candidate = Base64.getDecoder().decode(deriveHash(pin, saltBase64))
        val expected = Base64.getDecoder().decode(expectedHashBase64)
        return MessageDigest.isEqual(candidate, expected)
    }
}

@Serializable
data class AuthRecord(
    val primaryPinHash: String? = null,
    val primaryPinSalt: String? = null,
    val duressPinHash: String? = null,
    val duressPinSalt: String? = null,
    val failedAttempts: Int = 0,
    val lockedUntilMillis: Long = 0L
)

enum class PinVerifyOutcome {
    SUCCESS_REAL_WALLET,
    SUCCESS_DURESS_DECOY,
    WRONG_PIN,
    LOCKED_OUT,
    WIPE_TRIGGERED
}

data class PinVerifyResult(
    val outcome: PinVerifyOutcome,
    val remainingAttemptsBeforeLock: Int = 0,
    val lockedSecondsRemaining: Long = 0L
)

class AuthManager(private val cryptoVault: CryptoVault) {

    companion object {
        private const val AUTH_FILE = "auth_credentials.enc"
        private const val MAX_ATTEMPTS_WIPE = 10
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun loadRecord(): AuthRecord {
        val raw = cryptoVault.readEncrypted(AUTH_FILE) ?: return AuthRecord()
        return try {
            json.decodeFromString<AuthRecord>(raw)
        } catch (_: Exception) {
            AuthRecord()
        }
    }

    private fun saveRecord(record: AuthRecord) {
        cryptoVault.writeEncrypted(AUTH_FILE, json.encodeToString(record))
    }

    fun isPinConfigured(): Boolean = loadRecord().primaryPinHash != null

    fun isDuressPinConfigured(): Boolean = loadRecord().duressPinHash != null

    fun setPrimaryPin(pin: String) {
        require(pin.length == 6 && pin.all { it.isDigit() }) { "PIN harus 6 digit angka." }
        val current = loadRecord()
        val salt = PinCrypto.generateSalt()
        val hash = PinCrypto.deriveHash(pin, salt)
        saveRecord(
            current.copy(
                primaryPinHash = hash,
                primaryPinSalt = salt,
                failedAttempts = 0,
                lockedUntilMillis = 0L
            )
        )
    }

    fun setDuressPin(pin: String): Boolean {
        require(pin.length == 6 && pin.all { it.isDigit() }) { "Duress PIN harus 6 digit angka." }
        val current = loadRecord()
        // Reject if Duress PIN matches primary PIN
        if (current.primaryPinHash != null && current.primaryPinSalt != null) {
            if (PinCrypto.verifyConstantTime(pin, current.primaryPinSalt, current.primaryPinHash)) {
                return false
            }
        }
        val salt = PinCrypto.generateSalt()
        val hash = PinCrypto.deriveHash(pin, salt)
        saveRecord(current.copy(duressPinHash = hash, duressPinSalt = salt))
        return true
    }

    fun clearDuressPin() {
        val current = loadRecord()
        saveRecord(current.copy(duressPinHash = null, duressPinSalt = null))
    }

    fun getLockoutRemainingSeconds(nowMillis: Long = System.currentTimeMillis()): Long {
        val rec = loadRecord()
        if (rec.lockedUntilMillis <= nowMillis) return 0L
        return ((rec.lockedUntilMillis - nowMillis) + 999L) / 1000L
    }

    fun verifyPin(
        pin: String,
        wipeOnMaxFailed: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): PinVerifyResult {
        val rec = loadRecord()
        if (rec.lockedUntilMillis > nowMillis) {
            return PinVerifyResult(
                outcome = PinVerifyOutcome.LOCKED_OUT,
                lockedSecondsRemaining = ((rec.lockedUntilMillis - nowMillis) + 999L) / 1000L
            )
        }

        val primaryOk = rec.primaryPinHash != null &&
            rec.primaryPinSalt != null &&
            PinCrypto.verifyConstantTime(pin, rec.primaryPinSalt, rec.primaryPinHash)

        if (primaryOk) {
            saveRecord(rec.copy(failedAttempts = 0, lockedUntilMillis = 0L))
            return PinVerifyResult(PinVerifyOutcome.SUCCESS_REAL_WALLET)
        }

        val duressOk = rec.duressPinHash != null &&
            rec.duressPinSalt != null &&
            PinCrypto.verifyConstantTime(pin, rec.duressPinSalt, rec.duressPinHash)

        if (duressOk) {
            saveRecord(rec.copy(failedAttempts = 0, lockedUntilMillis = 0L))
            return PinVerifyResult(PinVerifyOutcome.SUCCESS_DURESS_DECOY)
        }

        val newFails = rec.failedAttempts + 1
        if (wipeOnMaxFailed && newFails >= MAX_ATTEMPTS_WIPE) {
            return PinVerifyResult(PinVerifyOutcome.WIPE_TRIGGERED)
        }

        val lockSeconds = when {
            newFails >= 7 -> 900L // 15 min
            newFails >= 5 -> 120L // 2 min
            newFails >= 3 -> 30L  // 30 sec
            else -> 0L
        }
        val lockedUntil = if (lockSeconds > 0L) nowMillis + lockSeconds * 1000L else 0L
        saveRecord(rec.copy(failedAttempts = newFails, lockedUntilMillis = lockedUntil))

        return if (lockSeconds > 0L) {
            PinVerifyResult(
                outcome = PinVerifyOutcome.LOCKED_OUT,
                lockedSecondsRemaining = lockSeconds
            )
        } else {
            PinVerifyResult(
                outcome = PinVerifyOutcome.WRONG_PIN,
                remainingAttemptsBeforeLock = (3 - newFails).coerceAtLeast(1)
            )
        }
    }
}
