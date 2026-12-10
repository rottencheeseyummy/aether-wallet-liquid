package com.aether.wallet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.wallet.domain.model.*
import com.aether.wallet.ui.components.*
import com.aether.wallet.ui.theme.LocalAetherPalette

@Composable
fun HomeScreen(
    state: WalletState,
    telemetry: SecurityTelemetry?,
    onNavigateDeposit: () -> Unit,
    onNavigateScan: () -> Unit,
    onNavigateTransfer: () -> Unit,
    onNavigateCards: () -> Unit,
    onNavigateSecurity: () -> Unit,
    onToggleStealth: () -> Unit,
    onToggleTheme: () -> Unit,
    onCycleCurrency: () -> Unit,
    onLockNow: () -> Unit
) {
    val p = LocalAetherPalette.current
    val stealth = state.settings.stealthHideBalances
    val vaultsTotal = remember(state.vaults) { state.vaults.sumOf { it.balanceIdr } }
    val netWorth = state.mainBalanceIdr + vaultsTotal
    val recurringTxs = remember(state.transactions) {
        state.transactions.filter { it.isRecurringCandidate }
    }
    val sparklinePoints = remember(state.transactions) {
        state.transactions.take(10).asReversed().map { it.balanceAfterIdr }
    }
    val totalIn = remember(state.transactions) {
        state.transactions.filter { it.amountIdr > 0 }.sumOf { it.amountIdr }
    }
    val totalOut = remember(state.transactions) {
        state.transactions.filter { it.amountIdr < 0 }.sumOf { -it.amountIdr }
    }
    var selectedTx by remember { mutableStateOf<TransactionRecord?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimalist iOS-style Top Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "AETHER",
                        color = p.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.4.sp
                    )
                    Text(
                        text = state.ownerName,
                        color = p.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val score = telemetry?.score ?: 100
                    val shieldColor = when {
                        score >= 85 -> p.positive
                        score >= 60 -> p.warning
                        else -> p.negative
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(shieldColor.copy(alpha = 0.14f))
                            .border(0.8.dp, shieldColor.copy(alpha = 0.35f), RoundedCornerShape(100.dp))
                            .clickable(onClick = onNavigateSecurity)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = "Security Score",
                            tint = shieldColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "$score%",
                            color = shieldColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SmallGlassIconPill(
                        icon = if (state.settings.themeMode == ThemeMode.OBSIDIAN_GLASS) {
                            Icons.Rounded.LightMode
                        } else {
                            Icons.Rounded.DarkMode
                        },
                        contentDescription = "Ubah Tema",
                        onClick = onToggleTheme
                    )

                    SmallGlassIconPill(
                        icon = Icons.Rounded.Lock,
                        contentDescription = "Kunci Vault",
                        onClick = onLockNow
                    )
                }
            }
        }

        // Hero Liquid Glass Balance Card
        item {
            LiquidGlassCard(
                elevated = true,
                cornerRadius = 30.dp,
                contentPadding = PaddingValues(22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Saldo Likuid Utama",
                        color = p.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(p.accentSoft)
                                .clickable(onClick = onCycleCurrency)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = state.settings.preferredDisplayCurrency,
                                color = p.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = if (stealth) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Stealth Mode",
                            tint = p.textSecondary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(onClick = onToggleStealth)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (stealth) "Rp •••••••••" else Formatters.formatIdr(state.mainBalanceIdr),
                    style = TextStyle(
                        color = p.textPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.1).sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (stealth) {
                            "Stealth Mode Aktif"
                        } else {
                            Formatters.formatSecondaryCurrency(
                                state.mainBalanceIdr,
                                state.settings.preferredDisplayCurrency
                            )
                        },
                        color = p.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Text(
                        text = if (stealth) "Vaults: ••••" else "Total Aset: ${Formatters.formatIdr(netWorth)}",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Quick Actions Glass Orbs Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LiquidQuickActionOrb(
                        label = "Deposit",
                        icon = Icons.Rounded.QrCode2,
                        accentTint = p.accent,
                        onClick = onNavigateDeposit
                    )
                    LiquidQuickActionOrb(
                        label = "Scan QRIS",
                        icon = Icons.Rounded.QrCodeScanner,
                        onClick = onNavigateScan
                    )
                    LiquidQuickActionOrb(
                        label = "Transfer",
                        icon = Icons.Rounded.NorthEast,
                        onClick = onNavigateTransfer
                    )
                    LiquidQuickActionOrb(
                        label = "Ghost Card",
                        icon = Icons.Rounded.CreditCard,
                        onClick = onNavigateCards
                    )
                }
            }
        }

        // Cashflow Pulse + Subscription Radar
        item {
            LiquidGlassCard(cornerRadius = 26.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Cashflow Pulse",
                            color = p.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Analitik arus kas & radar langganan",
                            color = p.textMuted,
                            fontSize = 12.sp
                        )
                    }
                    if (recurringTxs.isNotEmpty()) {
                        GlassBadge(
                            text = "${recurringTxs.size} Langganan",
                            color = p.accent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                CashflowSparkline(
                    points = sparklinePoints,
                    lineColor = p.accent
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.positive.copy(alpha = 0.08f))
                            .padding(12.dp)
                    ) {
                        Text("Masuk", color = p.textMuted, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (stealth) "Rp •••••" else Formatters.formatIdr(totalIn),
                            color = p.positive,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.negative.copy(alpha = 0.08f))
                            .padding(12.dp)
                    ) {
                        Text("Keluar", color = p.textMuted, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (stealth) "Rp •••••" else Formatters.formatIdr(totalOut),
                            color = p.negative,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Section Header: Cryptographic Ledger
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aktivitas Terakhir",
                    color = p.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "SHA-256 Verified",
                    color = p.positive,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        items(state.transactions.take(15), key = { it.id }) { tx ->
            TransactionGlassRow(
                tx = tx,
                stealth = stealth,
                onClick = { selectedTx = tx }
            )
        }
    }

    // Cryptographic Receipt Dialog
    selectedTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { selectedTx = null },
            containerColor = p.backgroundSecondary,
            titleContentColor = p.textPrimary,
            textContentColor = p.textSecondary,
            title = {
                Text(tx.title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Formatters.formatIdr(tx.amountIdr, showPlus = true),
                        color = if (tx.amountIdr >= 0) p.positive else p.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Detail: ${tx.subtitle}", fontSize = 13.sp)
                    Text("Waktu: ${Formatters.formatShortDate(tx.timestampMillis)}", fontSize = 13.sp)
                    Text("Referensi: ${tx.referenceId}", fontSize = 12.sp, color = p.textMuted)
                    Text(
                        text = "SHA-256 Block Hash:\n${tx.entryHash.take(32)}...",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = p.accent
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedTx = null }) {
                    Text("Tutup", color = p.accent)
                }
            }
        )
    }
}

@Composable
private fun SmallGlassIconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val p = LocalAetherPalette.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(p.glassElevatedTop, p.glassFillBottom)))
            .border(0.85.dp, p.glassBorderTop.copy(alpha = 0.6f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = p.textPrimary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun TransactionGlassRow(
    tx: TransactionRecord,
    stealth: Boolean,
    onClick: () -> Unit
) {
    val p = LocalAetherPalette.current
    val isCredit = tx.amountIdr >= 0L
    val icon = when (tx.type) {
        TxType.QRIS_DEPOSIT -> Icons.Rounded.QrCode2
        TxType.QRIS_PAYMENT -> Icons.Rounded.QrCodeScanner
        TxType.CARD_CHARGE -> Icons.Rounded.CreditCard
        TxType.VAULT_MOVE, TxType.AUTO_SWEEP -> Icons.Rounded.Savings
        TxType.ESCROW_LOCK, TxType.ESCROW_RELEASE -> Icons.Rounded.Gavel
        else -> Icons.Rounded.SwapHoriz
    }

    LiquidGlassCard(
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (isCredit) p.positive.copy(alpha = 0.14f) else p.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isCredit) p.positive else p.accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tx.title,
                    color = p.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${tx.subtitle} · ${Formatters.formatShortDate(tx.timestampMillis)}",
                    color = p.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (stealth) "••••" else Formatters.formatIdr(tx.amountIdr, showPlus = true),
                style = TextStyle(
                    color = if (isCredit) p.positive else p.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}
