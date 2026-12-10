package com.aether.wallet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.wallet.domain.model.*
import com.aether.wallet.ui.components.*
import com.aether.wallet.ui.theme.LocalAetherPalette

@Composable
fun VaultsAndSocialScreen(
    state: WalletState,
    initialTab: Int = 0,
    onCreateVault: (String, Long, Int, String) -> Unit,
    onMoveToVault: (String, Long) -> Unit,
    onWithdrawFromVault: (String, Long) -> Unit,
    onToggleAutoRule: (String) -> Unit,
    onSendTransfer: (String, Long, String) -> Unit,
    onCreateSplit: (String, Long, String) -> Unit,
    onMarkSplitPaid: (String, Int) -> Unit,
    onCreateEscrow: (String, String, Long, String) -> Unit,
    onReleaseEscrow: (String, String) -> Unit,
    onRefundEscrow: (String) -> Unit
) {
    val p = LocalAetherPalette.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var showCreateVaultDialog by remember { mutableStateOf(false) }
    var vaultActionTarget by remember { mutableStateOf<Pair<LiquidVault, Boolean>?>(null) } // Boolean: true=topup, false=withdraw
    var escrowReleaseTarget by remember { mutableStateOf<EscrowContract?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(modifier = Modifier.statusBarsPadding()) {
                Text(
                    text = "VAULTS & SOCIAL",
                    color = p.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.2.sp
                )
                Text(
                    text = "Vaults, Transfer & Escrow",
                    color = p.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // iOS Segmented Switch
        item {
            val labels = listOf("Liquid Vaults", "Transfer & Split", "P2P Escrow")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(p.glassFillTop)
                    .border(0.85.dp, p.glassBorderTop.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(4.dp)
            ) {
                labels.forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) p.pillPrimaryBg else Color.Transparent)
                            .clickable { selectedTab = idx }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) p.pillPrimaryText else p.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        when (selectedTab) {
            0 -> {
                item {
                    val totalVaults = state.vaults.sumOf { it.balanceIdr }
                    LiquidGlassCard(elevated = true, cornerRadius = 26.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Total Dana di Vault", color = p.textSecondary, fontSize = 12.sp)
                                Text(
                                    text = if (state.settings.stealthHideBalances) "Rp •••••••" else Formatters.formatIdr(totalVaults),
                                    color = p.textPrimary,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LiquidPillButton(
                                text = "Vault Baru",
                                icon = Icons.Rounded.Add,
                                onClick = { showCreateVaultDialog = true }
                            )
                        }
                    }
                }

                items(state.vaults, key = { it.id }) { vault ->
                    val locked = vault.isTimeLocked(System.currentTimeMillis())
                    val progress = (vault.balanceIdr.toFloat() / vault.targetIdr.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    LiquidGlassCard(cornerRadius = 24.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(vault.name, color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (locked) {
                                        "Time-Lock s/d ${Formatters.formatUnlockDate(vault.unlockTimestampMillis!!)}"
                                    } else {
                                        "Likuid · Est. ${vault.apyEstimatePercent}% APY"
                                    },
                                    color = if (locked) p.warning else p.textMuted,
                                    fontSize = 11.sp
                                )
                            }
                            GlassBadge(
                                text = if (locked) "LOCKED" else "${(progress * 100).toInt()}%",
                                color = if (locked) p.warning else p.accent
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = if (state.settings.stealthHideBalances) {
                                "Rp ••••• / ${Formatters.formatIdr(vault.targetIdr)}"
                            } else {
                                "${Formatters.formatIdr(vault.balanceIdr)} / ${Formatters.formatIdr(vault.targetIdr)}"
                            },
                            color = p.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (locked) p.warning else p.accent,
                            trackColor = p.divider,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(100.dp))
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidPillButton(
                                text = "Isi Vault",
                                icon = Icons.Rounded.ArrowDownward,
                                primary = true,
                                onClick = { vaultActionTarget = vault to true },
                                modifier = Modifier.weight(1f)
                            )
                            LiquidPillButton(
                                text = if (locked) "Terkunci" else "Tarik",
                                icon = if (locked) Icons.Rounded.Lock else Icons.Rounded.ArrowUpward,
                                primary = false,
                                enabled = !locked,
                                onClick = { vaultActionTarget = vault to false },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Smart Auto-Rules Card
                item {
                    LiquidGlassCard(cornerRadius = 24.dp) {
                        Text(
                            text = "Smart Auto-Rules",
                            color = p.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Otomatisasi alokasi dana setiap deposit QRIS atau transaksi keluar.",
                            color = p.textMuted,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        state.autoRules.forEach { rule ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rule.name, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (rule.trigger == AutoRuleTrigger.ON_QRIS_DEPOSIT_SWEEP) {
                                            "Trigger saat Deposit QRIS ≥ ${Formatters.formatIdr(rule.minTriggerAmountIdr)}"
                                        } else {
                                            "Bulatkan pengeluaran ke kelipatan Rp 10.000"
                                        },
                                        color = p.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(checked = rule.enabled, onCheckedChange = { onToggleAutoRule(rule.id) })
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    TransferSectionCard(onSendTransfer = onSendTransfer)
                }
                item {
                    SplitBillCreatorCard(onCreateSplit = onCreateSplit)
                }
                items(state.splitBills, key = { it.id }) { split ->
                    LiquidGlassCard(cornerRadius = 22.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(split.title, color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(Formatters.formatIdr(split.totalIdr), color = p.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        split.participants.forEachIndexed { idx, part ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(part.name, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Text(Formatters.formatIdr(part.shareIdr), color = p.textMuted, fontSize = 11.sp)
                                }
                                if (part.hasPaid) {
                                    GlassBadge("LUNAS", p.positive)
                                } else {
                                    TextButton(onClick = { onMarkSplitPaid(split.id, idx) }) {
                                        Text("Tandai Bayar", color = p.accent, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    EscrowCreatorCard(onCreateEscrow = onCreateEscrow)
                }
                items(state.escrows, key = { it.id }) { escrow ->
                    LiquidGlassCard(cornerRadius = 24.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(escrow.title, color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Rekening Bersama · ${escrow.counterparty}", color = p.textMuted, fontSize = 12.sp)
                            }
                            GlassBadge(
                                text = escrow.status.name,
                                color = when (escrow.status) {
                                    EscrowStatus.LOCKED -> p.warning
                                    EscrowStatus.RELEASED -> p.positive
                                    EscrowStatus.REFUNDED -> p.textMuted
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = Formatters.formatIdr(escrow.amountIdr),
                            color = p.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Hint Kode Rilis SHA-256: ${escrow.releaseCodeHint}",
                            color = p.textMuted,
                            fontSize = 11.sp
                        )
                        if (escrow.status == EscrowStatus.LOCKED) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LiquidPillButton(
                                    text = "Rilis Dana",
                                    icon = Icons.Rounded.LockOpen,
                                    primary = true,
                                    onClick = { escrowReleaseTarget = escrow },
                                    modifier = Modifier.weight(1f)
                                )
                                LiquidPillButton(
                                    text = "Refund",
                                    icon = Icons.Rounded.Undo,
                                    primary = false,
                                    onClick = { onRefundEscrow(escrow.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateVaultDialog) {
        CreateVaultDialog(
            onDismiss = { showCreateVaultDialog = false },
            onConfirm = { name, target, lockDays ->
                onCreateVault(name, target, lockDays, "spark")
                showCreateVaultDialog = false
            }
        )
    }

    vaultActionTarget?.let { (vault, isTopup) ->
        VaultTransferDialog(
            vault = vault,
            isTopup = isTopup,
            onDismiss = { vaultActionTarget = null },
            onConfirm = { amt ->
                if (isTopup) onMoveToVault(vault.id, amt) else onWithdrawFromVault(vault.id, amt)
                vaultActionTarget = null
            }
        )
    }

    escrowReleaseTarget?.let { escrow ->
        ReleaseEscrowDialog(
            escrow = escrow,
            onDismiss = { escrowReleaseTarget = null },
            onConfirm = { code ->
                onReleaseEscrow(escrow.id, code)
                escrowReleaseTarget = null
            }
        )
    }
}

@Composable
private fun TransferSectionCard(onSendTransfer: (String, Long, String) -> Unit) {
    val p = LocalAetherPalette.current
    var recipient by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    LiquidGlassCard(elevated = true, cornerRadius = 24.dp) {
        Text("Aether Instant P2P Transfer", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = recipient,
            onValueChange = { recipient = it },
            label = { Text("Handle / Nomor Tujuan (mis. @nadia.aether)") },
            singleLine = true,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it.filter { c -> c.isDigit() }.take(10) },
            label = { Text("Nominal (IDR)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Catatan") },
            singleLine = true,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))
        LiquidPillButton(
            text = "Kirim Sekarang",
            icon = Icons.Rounded.Send,
            onClick = {
                onSendTransfer(recipient, amount.toLongOrNull() ?: 0L, note)
                recipient = ""
                amount = ""
                note = ""
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SplitBillCreatorCard(onCreateSplit: (String, Long, String) -> Unit) {
    val p = LocalAetherPalette.current
    var title by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var names by remember { mutableStateOf("") }

    LiquidGlassCard(cornerRadius = 24.dp) {
        Text("Smart Split Bill", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("Bagi tagihan otomatis dan tandai pelunasan langsung ke saldo.", color = p.textMuted, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Nama Tagihan (mis. Makan Malam)") },
            singleLine = true,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = total,
            onValueChange = { total = it.filter { c -> c.isDigit() }.take(10) },
            label = { Text("Total Tagihan (IDR)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = names,
            onValueChange = { names = it },
            label = { Text("Teman (pisahkan koma: Raka, Dimas, Siska)") },
            singleLine = true,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))
        LiquidPillButton(
            text = "Buat Split Bill",
            icon = Icons.Rounded.GroupAdd,
            primary = false,
            onClick = {
                onCreateSplit(title, total.toLongOrNull() ?: 0L, names)
                title = ""
                total = ""
                names = ""
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun EscrowCreatorCard(onCreateEscrow: (String, String, Long, String) -> Unit) {
    val p = LocalAetherPalette.current
    var title by remember { mutableStateOf("") }
    var party by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    LiquidGlassCard(elevated = true, cornerRadius = 24.dp) {
        Text("Buat P2P Escrow (Rekber Kriptografis)", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("Dana dikunci hingga kode rilis 6-digit (SHA-256) dimasukkan saat barang/jasa diterima.", color = p.textMuted, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Deskripsi Deal / Milestone") },
            singleLine = true,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = party,
            onValueChange = { party = it },
            label = { Text("Handle Lawan Transaksi (mis. @vendor)") },
            singleLine = true,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() }.take(10) },
                label = { Text("Nominal") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = glassTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text("Kode 6-Digit") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = glassTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        LiquidPillButton(
            text = "Kunci Dana Escrow",
            icon = Icons.Rounded.Gavel,
            onClick = {
                onCreateEscrow(title, party, amount.toLongOrNull() ?: 0L, code)
                title = ""
                party = ""
                amount = ""
                code = ""
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CreateVaultDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, Long, Int) -> Unit
) {
    val p = LocalAetherPalette.current
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("5000000") }
    var lockDays by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.backgroundSecondary,
        title = { Text("Buat Liquid Vault", color = p.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Vault (mis. Dana Darurat)") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it.filter { c -> c.isDigit() }.take(11) },
                    label = { Text("Target Dana (IDR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )
                Text("Time-Lock Anti Impulsif:", color = p.textSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Bebas", 7 to "7 Hari", 30 to "30 Hari", 90 to "90 Hari").forEach { (d, lbl) ->
                        val active = lockDays == d
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) p.accentSoft else p.glassFillBottom)
                                .border(0.8.dp, if (active) p.accent else p.divider, RoundedCornerShape(10.dp))
                                .clickable { lockDays = d }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (active) p.accent else p.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, target.toLongOrNull() ?: 1_000_000L, lockDays) }) {
                Text("Buat", color = p.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = p.textMuted) }
        }
    )
}

@Composable
private fun VaultTransferDialog(
    vault: LiquidVault,
    isTopup: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val p = LocalAetherPalette.current
    var amount by remember { mutableStateOf("250000") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.backgroundSecondary,
        title = { Text(if (isTopup) "Isi ${vault.name}" else "Tarik dari ${vault.name}", color = p.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() }.take(10) },
                label = { Text("Nominal (IDR)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = glassTextFieldColors(),
                shape = RoundedCornerShape(14.dp)
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(amount.toLongOrNull() ?: 0L) }) {
                Text(if (isTopup) "Pindahkan" else "Tarik", color = p.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = p.textMuted) }
        }
    )
}

@Composable
private fun ReleaseEscrowDialog(
    escrow: EscrowContract,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val p = LocalAetherPalette.current
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.backgroundSecondary,
        title = { Text("Verifikasi Kode Rilis Escrow", color = p.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Masukkan 6-digit kode rilis untuk mengirim ${Formatters.formatIdr(escrow.amountIdr)} ke ${escrow.counterparty}.", color = p.textSecondary, fontSize = 12.sp)
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text("6-Digit Release Code") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(code) }) {
                Text("Rilis Dana", color = p.positive, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = p.textMuted) }
        }
    )
}
