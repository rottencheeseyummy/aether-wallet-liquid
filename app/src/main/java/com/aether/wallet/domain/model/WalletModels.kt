package com.aether.wallet.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    OBSIDIAN_GLASS,
    PEARL_GLASS
}

@Serializable
enum class TxType {
    QRIS_DEPOSIT,
    QRIS_PAYMENT,
    TRANSFER_OUT,
    TRANSFER_IN,
    VAULT_MOVE,
    CARD_CHARGE,
    ESCROW_LOCK,
    ESCROW_RELEASE,
    AUTO_SWEEP,
    SPLIT_SETTLE
}

@Serializable
enum class TxCategory {
    DEPOSIT,
    DINING,
    SUBSCRIPTION,
    TRANSPORT,
    CLOUD_TECH,
    TRANSFER,
    VAULT,
    ESCROW,
    SHOPPING
}

@Serializable
data class TransactionRecord(
    val id: String,
    val title: String,
    val subtitle: String,
    val amountIdr: Long, // positive = credit, negative = debit
    val balanceAfterIdr: Long,
    val timestampMillis: Long,
    val type: TxType,
    val category: TxCategory,
    val referenceId: String,
    val isRecurringCandidate: Boolean = false,
    val prevHash: String,
    val entryHash: String
)

@Serializable
data class LiquidVault(
    val id: String,
    val name: String,
    val iconKey: String, // "shield", "flight", "cpu", "spark", "lock"
    val balanceIdr: Long,
    val targetIdr: Long,
    val unlockTimestampMillis: Long? = null, // null = liquid anytime, non-null = cryptographically time-locked
    val autoRoundupTarget: Boolean = false,
    val apyEstimatePercent: Double = 4.2
) {
    fun isTimeLocked(nowMillis: Long): Boolean =
        unlockTimestampMillis != null && nowMillis < unlockTimestampMillis
}

@Serializable
enum class GhostCardMode {
    SINGLE_USE_BURNER,
    MERCHANT_LOCKED,
    BUDGET_CAPPED
}

@Serializable
data class GhostCard(
    val id: String,
    val label: String,
    val mode: GhostCardMode,
    val pan: String,
    val expiry: String,
    val cvvSeed: String,
    val limitIdr: Long,
    val spentIdr: Long = 0L,
    val lockedMerchant: String? = null,
    val isFrozen: Boolean = false,
    val isBurned: Boolean = false,
    val createdAtMillis: Long,
    val isRealLinkedCard: Boolean = false,
    val staticCvv: String? = null
)

@Serializable
data class SplitParticipant(
    val name: String,
    val shareIdr: Long,
    val hasPaid: Boolean = false
)

@Serializable
data class SplitBill(
    val id: String,
    val title: String,
    val totalIdr: Long,
    val createdAtMillis: Long,
    val participants: List<SplitParticipant>
)

@Serializable
enum class EscrowStatus {
    LOCKED,
    RELEASED,
    REFUNDED
}

@Serializable
data class EscrowContract(
    val id: String,
    val title: String,
    val counterparty: String,
    val amountIdr: Long,
    val releaseCodeHash: String, // SHA-256 of 6-digit release code
    val releaseCodeHint: String, // Masked hint or visible only to creator in demo
    val status: EscrowStatus = EscrowStatus.LOCKED,
    val createdAtMillis: Long
)

@Serializable
enum class AutoRuleTrigger {
    ON_QRIS_DEPOSIT_SWEEP,
    ON_SPEND_ROUNDUP_10K
}

@Serializable
data class AutoRule(
    val id: String,
    val name: String,
    val trigger: AutoRuleTrigger,
    val targetVaultId: String,
    val percentage: Int = 10,
    val minTriggerAmountIdr: Long = 50_000L,
    val enabled: Boolean = true
)

@Serializable
enum class OrderKuotaMode {
    OKECONNECT_GATEWAY,
    ORDERKUOTA_DIRECT_V2,
    CUSTOM_H2H_BRIDGE
}

@Serializable
data class OrderKuotaConfig(
    val mode: OrderKuotaMode = OrderKuotaMode.OKECONNECT_GATEWAY,
    val merchantId: String = "",
    val apiKey: String = "",
    val authUsername: String = "",
    val authToken: String = "",
    val customBridgeUrl: String = "",
    val staticQrisPayload: String = "",
    val useUniqueCode: Boolean = true,
    val sandboxMode: Boolean = true,
    val certPinSha256: String = ""
)

@Serializable
enum class DepositStatus {
    AWAITING_PAYMENT,
    CONFIRMED,
    EXPIRED,
    CANCELLED
}

@Serializable
data class PendingDeposit(
    val id: String,
    val baseAmountIdr: Long,
    val uniqueCode: Int,
    val totalAmountIdr: Long,
    val dynamicQrisPayload: String,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val status: DepositStatus = DepositStatus.AWAITING_PAYMENT,
    val matchedIssuerReff: String? = null,
    val matchedIssuerName: String? = null,
    val lastCheckedMillis: Long = 0L,
    val lastPollMessage: String = "Menunggu pembayaran QRIS..."
)

@Serializable
enum class AuditSeverity {
    INFO,
    WARNING,
    CRITICAL
}

@Serializable
data class SecurityAuditEntry(
    val id: String,
    val event: String,
    val detail: String,
    val severity: AuditSeverity,
    val timestampMillis: Long
)

@Serializable
data class WalletSettings(
    val themeMode: ThemeMode = ThemeMode.OBSIDIAN_GLASS,
    val flagSecureEnabled: Boolean = true,
    val biometricEnabled: Boolean = true,
    val stealthHideBalances: Boolean = false,
    val autoLockSeconds: Int = 60,
    val wipeAfterMaxFailedPin: Boolean = false,
    val preferredDisplayCurrency: String = "IDR" // IDR, USD, SGD, JPY
)

@Serializable
data class WalletState(
    val ownerName: String = "Operator",
    val walletHandle: String = "@operator.aether",
    val mainBalanceIdr: Long = 4_850_000L,
    val transactions: List<TransactionRecord> = emptyList(),
    val vaults: List<LiquidVault> = emptyList(),
    val ghostCards: List<GhostCard> = emptyList(),
    val splitBills: List<SplitBill> = emptyList(),
    val escrows: List<EscrowContract> = emptyList(),
    val autoRules: List<AutoRule> = emptyList(),
    val orderKuotaConfig: OrderKuotaConfig = OrderKuotaConfig(),
    val activeDeposit: PendingDeposit? = null,
    val consumedIssuerRefs: Set<String> = emptySet(),
    val auditLogs: List<SecurityAuditEntry> = emptyList(),
    val settings: WalletSettings = WalletSettings()
)

data class ThreatCheck(
    val id: String,
    val title: String,
    val passed: Boolean,
    val detail: String,
    val weight: Int
)

data class SecurityTelemetry(
    val score: Int,
    val checks: List<ThreatCheck>,
    val apkCertSha256: String,
    val ledgerValid: Boolean,
    val ledgerMessage: String,
    val scannedAtMillis: Long
)
