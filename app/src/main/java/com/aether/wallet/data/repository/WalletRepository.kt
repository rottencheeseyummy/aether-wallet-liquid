package com.aether.wallet.data.repository

import com.aether.wallet.domain.engine.CardGenerator
import com.aether.wallet.domain.engine.LedgerIntegrity
import com.aether.wallet.domain.engine.QrisEngine
import com.aether.wallet.domain.model.*
import com.aether.wallet.security.CryptoVault
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class WalletRepository(private val cryptoVault: CryptoVault) {

    companion object {
        private const val STATE_FILE = "wallet_state.enc"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadState(): WalletState {
        val raw = cryptoVault.readEncrypted(STATE_FILE)
        if (raw != null) {
            try {
                return json.decodeFromString<WalletState>(raw)
            } catch (_: Exception) {
                // Fall through to clean initial seed if corrupted
            }
        }
        val initial = createSeedState()
        saveState(initial)
        return initial
    }

    fun saveState(state: WalletState) {
        cryptoVault.writeEncrypted(STATE_FILE, json.encodeToString(state))
    }

    fun wipeAll() {
        cryptoVault.wipeAll()
    }

    fun createSeedState(): WalletState {
        val now = System.currentTimeMillis()
        val day = 86_400_000L

        val txChronological = mutableListOf<TransactionRecord>()
        var runningBalance = 0L
        var prevHash = LedgerIntegrity.GENESIS_HASH

        fun addSeedTx(
            id: String,
            title: String,
            subtitle: String,
            amount: Long,
            ts: Long,
            type: TxType,
            cat: TxCategory,
            ref: String,
            recurring: Boolean = false
        ) {
            runningBalance += amount
            val signed = LedgerIntegrity.signTransaction(
                TransactionRecord(
                    id = id,
                    title = title,
                    subtitle = subtitle,
                    amountIdr = amount,
                    balanceAfterIdr = runningBalance,
                    timestampMillis = ts,
                    type = type,
                    category = cat,
                    referenceId = ref,
                    isRecurringCandidate = recurring,
                    prevHash = prevHash,
                    entryHash = ""
                )
            )
            prevHash = signed.entryHash
            txChronological.add(signed)
        }

        addSeedTx("TX-1001", "Deposit QRIS OrderKuota", "BCA Mobile · Auto-Verified", 3_500_000L, now - 6 * day, TxType.QRIS_DEPOSIT, TxCategory.DEPOSIT, "OK-20261204001")
        addSeedTx("TX-1002", "Cloudflare Workers Pro", "Ghost Card •••• 4419", -165_000L, now - 5 * day, TxType.CARD_CHARGE, TxCategory.SUBSCRIPTION, "GC-CF-01", recurring = true)
        addSeedTx("TX-1003", "Kopi Tuku Kemang", "QRIS Scan & Pay", -48_000L, now - 4 * day, TxType.QRIS_PAYMENT, TxCategory.DINING, "QR-TUKU-88")
        addSeedTx("TX-1004", "Deposit QRIS OrderKuota", "GoPay · Auto-Verified", 2_000_000L, now - 3 * day, TxType.QRIS_DEPOSIT, TxCategory.DEPOSIT, "OK-20261207042")
        addSeedTx("TX-1005", "Spotify Duo", "Ghost Card •••• 9021", -71_500L, now - 2 * day, TxType.CARD_CHARGE, TxCategory.SUBSCRIPTION, "GC-SP-09", recurring = true)
        addSeedTx("TX-1006", "OpenAI API Credits", "Ghost Card •••• 4419", -320_000L, now - 1 * day, TxType.CARD_CHARGE, TxCategory.CLOUD_TECH, "GC-AI-77", recurring = true)
        addSeedTx("TX-1007", "Transfer @nadia.aether", "Split Dinner Senopati", -185_500L, now - 6 * 3_600_000L, TxType.TRANSFER_OUT, TxCategory.TRANSFER, "TR-88210")

        val vaults = listOf(
            LiquidVault(
                id = "VLT-1",
                name = "Emergency Reserve",
                iconKey = "shield",
                balanceIdr = 6_250_000L,
                targetIdr = 10_000_000L,
                unlockTimestampMillis = null,
                autoRoundupTarget = true,
                apyEstimatePercent = 4.6
            ),
            LiquidVault(
                id = "VLT-2",
                name = "Hardware & Rig Vault",
                iconKey = "cpu",
                balanceIdr = 3_400_000L,
                targetIdr = 8_000_000L,
                unlockTimestampMillis = now + 30 * day, // Time-locked 30 days
                autoRoundupTarget = false,
                apyEstimatePercent = 5.4
            ),
            LiquidVault(
                id = "VLT-3",
                name = "Tokyo Autumn Trip",
                iconKey = "flight",
                balanceIdr = 2_100_000L,
                targetIdr = 15_000_000L,
                unlockTimestampMillis = null,
                autoRoundupTarget = false,
                apyEstimatePercent = 4.2
            )
        )

        val cards = listOf(
            GhostCard(
                id = "GC-1",
                label = "Cloud & SaaS Shield",
                mode = GhostCardMode.MERCHANT_LOCKED,
                pan = CardGenerator.generateLuhnPan(CardGenerator.VISA_VIRTUAL_BIN),
                expiry = CardGenerator.generateExpiry(3),
                cvvSeed = CardGenerator.generateCvvSeed(),
                limitIdr = 1_500_000L,
                spentIdr = 485_000L,
                lockedMerchant = "Cloudflare / OpenAI",
                isFrozen = false,
                isBurned = false,
                createdAtMillis = now - 10 * day
            ),
            GhostCard(
                id = "GC-2",
                label = "One-Time Checkout Burner",
                mode = GhostCardMode.SINGLE_USE_BURNER,
                pan = CardGenerator.generateLuhnPan(CardGenerator.MASTERCARD_VIRTUAL_BIN),
                expiry = CardGenerator.generateExpiry(1),
                cvvSeed = CardGenerator.generateCvvSeed(),
                limitIdr = 500_000L,
                spentIdr = 0L,
                lockedMerchant = null,
                isFrozen = false,
                isBurned = false,
                createdAtMillis = now - 2 * day
            )
        )

        val splits = listOf(
            SplitBill(
                id = "SPL-1",
                title = "Omakase Senopati",
                totalIdr = 742_000L,
                createdAtMillis = now - 1 * day,
                participants = listOf(
                    SplitParticipant("Operator (Anda)", 185_500L, hasPaid = true),
                    SplitParticipant("Nadia", 185_500L, hasPaid = true),
                    SplitParticipant("Raka", 185_500L, hasPaid = false),
                    SplitParticipant("Dimas", 185_500L, hasPaid = false)
                )
            )
        )

        val escrows = listOf(
            EscrowContract(
                id = "ESC-1",
                title = "Desain UI 3D Icon Pack",
                counterparty = "@studio.kuro",
                amountIdr = 750_000L,
                releaseCodeHash = LedgerIntegrity.sha256Hex("849201"),
                releaseCodeHint = "84••01",
                status = EscrowStatus.LOCKED,
                createdAtMillis = now - 12 * 3_600_000L
            )
        )

        val rules = listOf(
            AutoRule(
                id = "RULE-1",
                name = "Auto-Sweep 10% Deposit ke Emergency",
                trigger = AutoRuleTrigger.ON_QRIS_DEPOSIT_SWEEP,
                targetVaultId = "VLT-1",
                percentage = 10,
                minTriggerAmountIdr = 50_000L,
                enabled = true
            ),
            AutoRule(
                id = "RULE-2",
                name = "Spare Change Roundup Rp 10.000",
                trigger = AutoRuleTrigger.ON_SPEND_ROUNDUP_10K,
                targetVaultId = "VLT-1",
                percentage = 0,
                minTriggerAmountIdr = 1_000L,
                enabled = true
            )
        )

        val auditLogs = listOf(
            SecurityAuditEntry(
                id = "AUD-1",
                event = "Vault Initialized",
                detail = "Hardware Keystore AES-256-GCM + SHA-256 Hash Ledger aktif.",
                severity = AuditSeverity.INFO,
                timestampMillis = now
            )
        )

        return WalletState(
            ownerName = "Operator",
            walletHandle = "@operator.aether",
            mainBalanceIdr = runningBalance,
            transactions = txChronological.asReversed(),
            vaults = vaults,
            ghostCards = cards,
            splitBills = splits,
            escrows = escrows,
            autoRules = rules,
            orderKuotaConfig = OrderKuotaConfig(
                mode = OrderKuotaMode.OKECONNECT_GATEWAY,
                staticQrisPayload = QrisEngine.DEFAULT_SANDBOX_STATIC_QRIS,
                useUniqueCode = true,
                sandboxMode = true
            ),
            auditLogs = auditLogs
        )
    }

    /**
     * Plausible low-balance Decoy Wallet opened silently when the Duress/Panic PIN is entered.
     * Never writes back over the real encrypted vault!
     */
    fun createDecoyState(): WalletState {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val tx1 = LedgerIntegrity.signTransaction(
            TransactionRecord(
                id = "DC-1",
                title = "Deposit QRIS",
                subtitle = "Transfer Masuk",
                amountIdr = 350_000L,
                balanceAfterIdr = 350_000L,
                timestampMillis = now - 3 * day,
                type = TxType.QRIS_DEPOSIT,
                category = TxCategory.DEPOSIT,
                referenceId = "OK-DC-001",
                prevHash = LedgerIntegrity.GENESIS_HASH,
                entryHash = ""
            )
        )
        val tx2 = LedgerIntegrity.signTransaction(
            TransactionRecord(
                id = "DC-2",
                title = "Indomaret Point",
                subtitle = "QRIS Scan",
                amountIdr = -42_500L,
                balanceAfterIdr = 307_500L,
                timestampMillis = now - 1 * day,
                type = TxType.QRIS_PAYMENT,
                category = TxCategory.SHOPPING,
                referenceId = "QR-IDM-12",
                prevHash = tx1.entryHash,
                entryHash = ""
            )
        )
        val tx3 = LedgerIntegrity.signTransaction(
            TransactionRecord(
                id = "DC-3",
                title = "Kopi Kenangan",
                subtitle = "QRIS Scan",
                amountIdr = -29_000L,
                balanceAfterIdr = 278_500L,
                timestampMillis = now - 4 * 3_600_000L,
                type = TxType.QRIS_PAYMENT,
                category = TxCategory.DINING,
                referenceId = "QR-KK-09",
                prevHash = tx2.entryHash,
                entryHash = ""
            )
        )

        return WalletState(
            ownerName = "Operator",
            walletHandle = "@operator.aether",
            mainBalanceIdr = 278_500L,
            transactions = listOf(tx3, tx2, tx1),
            vaults = listOf(
                LiquidVault(
                    id = "VLT-D1",
                    name = "Tabungan Harian",
                    iconKey = "spark",
                    balanceIdr = 120_000L,
                    targetIdr = 500_000L
                )
            ),
            ghostCards = emptyList(),
            splitBills = emptyList(),
            escrows = emptyList(),
            autoRules = emptyList(),
            auditLogs = listOf(
                SecurityAuditEntry(
                    id = "AUD-D1",
                    event = "Session Started",
                    detail = "Wallet session active.",
                    severity = AuditSeverity.INFO,
                    timestampMillis = now
                )
            )
        )
    }
}
