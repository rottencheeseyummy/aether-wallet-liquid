package com.aether.wallet.domain.engine

import com.aether.wallet.domain.model.TransactionRecord
import java.security.MessageDigest

data class LedgerVerificationResult(
    val isValid: Boolean,
    val verifiedCount: Int,
    val message: String
)

/**
 * Cryptographic SHA-256 hash-chained local transaction ledger.
 * Detects unauthorized tampering with stored balances, amounts, or history order.
 */
object LedgerIntegrity {

    const val GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000"

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeEntryHash(
        id: String,
        title: String,
        amountIdr: Long,
        balanceAfterIdr: Long,
        timestampMillis: Long,
        typeName: String,
        referenceId: String,
        prevHash: String
    ): String {
        val canonical = "$id|$title|$amountIdr|$balanceAfterIdr|$timestampMillis|$typeName|$referenceId|$prevHash"
        return sha256Hex(canonical)
    }

    fun signTransaction(record: TransactionRecord): TransactionRecord {
        val hash = computeEntryHash(
            id = record.id,
            title = record.title,
            amountIdr = record.amountIdr,
            balanceAfterIdr = record.balanceAfterIdr,
            timestampMillis = record.timestampMillis,
            typeName = record.type.name,
            referenceId = record.referenceId,
            prevHash = record.prevHash
        )
        return record.copy(entryHash = hash)
    }

    /**
     * Transactions are stored newest-first in UI lists, so verification walks oldest -> newest.
     */
    fun verifyChain(transactionsNewestFirst: List<TransactionRecord>): LedgerVerificationResult {
        if (transactionsNewestFirst.isEmpty()) {
            return LedgerVerificationResult(true, 0, "Ledger kosong & valid (Genesis).")
        }
        val chronological = transactionsNewestFirst.asReversed()
        var expectedPrevHash = GENESIS_HASH
        chronological.forEachIndexed { index, tx ->
            if (tx.prevHash != expectedPrevHash) {
                return LedgerVerificationResult(
                    isValid = false,
                    verifiedCount = index,
                    message = "Tamper terdeteksi pada blok #$index (${tx.id}): rantai hash terputus."
                )
            }
            val recomputed = computeEntryHash(
                id = tx.id,
                title = tx.title,
                amountIdr = tx.amountIdr,
                balanceAfterIdr = tx.balanceAfterIdr,
                timestampMillis = tx.timestampMillis,
                typeName = tx.type.name,
                referenceId = tx.referenceId,
                prevHash = tx.prevHash
            )
            if (recomputed != tx.entryHash) {
                return LedgerVerificationResult(
                    isValid = false,
                    verifiedCount = index,
                    message = "Integritas SHA-256 gagal pada transaksi ${tx.id}."
                )
            }
            expectedPrevHash = tx.entryHash
        }
        return LedgerVerificationResult(
            isValid = true,
            verifiedCount = chronological.size,
            message = "${chronological.size} blok ledger terverifikasi SHA-256 utuh."
        )
    }
}
