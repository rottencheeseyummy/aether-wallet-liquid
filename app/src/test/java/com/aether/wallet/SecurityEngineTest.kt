package com.aether.wallet

import com.aether.wallet.domain.engine.CardGenerator
import com.aether.wallet.domain.engine.LedgerIntegrity
import com.aether.wallet.domain.model.TransactionRecord
import com.aether.wallet.domain.model.TxCategory
import com.aether.wallet.domain.model.TxType
import com.aether.wallet.security.AesGcmCipher
import com.aether.wallet.security.PinCrypto
import org.junit.Assert.*
import org.junit.Test
import javax.crypto.AEADBadTagException

class SecurityEngineTest {

    @Test
    fun aes256GcmEncryptDecryptAndRejectTampering() {
        val key = AesGcmCipher.generateEphemeralKey()
        val aad = "aether::wallet_state.enc".toByteArray()
        val secret = """{"balance":9500000,"apiKey":"OK-SECRET-999"}""".toByteArray()

        val encrypted = AesGcmCipher.encrypt(secret, key, aad)
        val decrypted = AesGcmCipher.decrypt(encrypted, key, aad)
        assertArrayEquals(secret, decrypted)

        // Flip 1 bit in ciphertext -> GCM authentication tag MUST fail
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 0x01).toByte()
        assertThrows(AEADBadTagException::class.java) {
            AesGcmCipher.decrypt(encrypted, key, aad)
        }
    }

    @Test
    fun pbkdf2PinHashingVerifiesConstantTime() {
        val salt = PinCrypto.generateSalt()
        val hash = PinCrypto.deriveHash("482910", salt)
        assertTrue(PinCrypto.verifyConstantTime("482910", salt, hash))
        assertFalse(PinCrypto.verifyConstantTime("482911", salt, hash))
    }

    @Test
    fun hashChainedLedgerDetectsBalanceModification() {
        val tx1 = LedgerIntegrity.signTransaction(
            TransactionRecord(
                id = "TX-1",
                title = "Deposit",
                subtitle = "OrderKuota",
                amountIdr = 100_000L,
                balanceAfterIdr = 100_000L,
                timestampMillis = 1000L,
                type = TxType.QRIS_DEPOSIT,
                category = TxCategory.DEPOSIT,
                referenceId = "OK-1",
                prevHash = LedgerIntegrity.GENESIS_HASH,
                entryHash = ""
            )
        )
        val tx2 = LedgerIntegrity.signTransaction(
            TransactionRecord(
                id = "TX-2",
                title = "Kopi",
                subtitle = "QRIS",
                amountIdr = -25_000L,
                balanceAfterIdr = 75_000L,
                timestampMillis = 2000L,
                type = TxType.QRIS_PAYMENT,
                category = TxCategory.DINING,
                referenceId = "QR-2",
                prevHash = tx1.entryHash,
                entryHash = ""
            )
        )

        // Newest-first order
        val valid = LedgerIntegrity.verifyChain(listOf(tx2, tx1))
        assertTrue(valid.isValid)
        assertEquals(2, valid.verifiedCount)

        // Tamper amount on tx1
        val forgedTx1 = tx1.copy(amountIdr = 999_999L)
        val tampered = LedgerIntegrity.verifyChain(listOf(tx2, forgedTx1))
        assertFalse(tampered.isValid)
    }

    @Test
    fun ghostCardGeneratesValidLuhnPanAndRotatingCvv() {
        repeat(20) {
            val visaPan = CardGenerator.generateLuhnPan(CardGenerator.VISA_VIRTUAL_BIN)
            val mcPan = CardGenerator.generateLuhnPan(CardGenerator.MASTERCARD_VIRTUAL_BIN)
            assertEquals(16, visaPan.length)
            assertEquals("VISA", CardGenerator.detectNetwork(visaPan))
            assertTrue("PAN $visaPan must pass Luhn", CardGenerator.isValidLuhn(visaPan))
            assertEquals("MASTERCARD", CardGenerator.detectNetwork(mcPan))
            assertTrue("PAN $mcPan must pass Luhn", CardGenerator.isValidLuhn(mcPan))
        }

        val seed = CardGenerator.generateCvvSeed()
        val (cvv1, rem1) = CardGenerator.computeRotatingCvv(seed, 1_700_000_000_000L)
        val (cvv2, _) = CardGenerator.computeRotatingCvv(seed, 1_700_000_005_000L) // Same 5-min window
        val (cvvNextWindow, _) = CardGenerator.computeRotatingCvv(seed, 1_700_000_350_000L) // Next 5-min window
        assertEquals(3, cvv1.length)
        assertTrue(rem1 in 1..300)
        assertEquals(cvv1, cvv2)
        assertNotEquals(cvv1, cvvNextWindow)
    }
}
