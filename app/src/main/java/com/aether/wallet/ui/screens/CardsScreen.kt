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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.wallet.domain.engine.CardGenerator
import com.aether.wallet.domain.model.GhostCard
import com.aether.wallet.domain.model.GhostCardMode
import com.aether.wallet.domain.model.WalletState
import com.aether.wallet.ui.components.*
import com.aether.wallet.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay

@Composable
fun CardsScreen(
    state: WalletState,
    onCreateCard: (String, GhostCardMode, Long, String?, Boolean) -> Unit,
    onLinkRealCard: (String, String, String, String, Long) -> Unit,
    onToggleFreeze: (String) -> Unit,
    onDeleteCard: (String) -> Unit,
    onChargeCard: (String, String, Long) -> Unit,
    onCopySensitive: (String, String) -> Unit
) {
    val p = LocalAetherPalette.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var testChargeTarget by remember { mutableStateOf<GhostCard?>(null) }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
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
                        text = "GHOST & VAULT CARDS",
                        color = p.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.2.sp
                    )
                    Text(
                        text = "Kartu Virtual & Brankas",
                        color = p.textPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                LiquidPillButton(
                    text = "Tambah",
                    icon = Icons.Rounded.Add,
                    onClick = { showCreateDialog = true }
                )
            }
        }

        item {
            LiquidGlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Kartu Virtual (SIM) dibuat lokal untuk simulasi Burner/Merchant Lock & CVV rotasi 5 menit (tidak terdaftar di jaringan bank/Stripe). Untuk transaksi situs asli, simpan kartu Debit/Kredit/VCC resmi Anda lewat menu 'Kartu Asli / VCC' (terenkripsi Keystore AES-256-GCM).",
                        color = p.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        if (state.ghostCards.isEmpty()) {
            item {
                LiquidGlassCard(cornerRadius = 26.dp) {
                    Text(
                        text = "Belum ada kartu aktif.",
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap Tambah untuk membuat kartu simulasi atau menyimpan kartu VCC/bank resmi Anda di brankas terenkripsi.",
                        color = p.textMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }

        items(state.ghostCards, key = { it.id }) { card ->
            GhostCardGlassItem(
                card = card,
                nowMillis = nowMillis,
                onToggleFreeze = { onToggleFreeze(card.id) },
                onDelete = { onDeleteCard(card.id) },
                onCopyPan = { onCopySensitive("Nomor Kartu ${card.label}", card.pan) },
                onTestCharge = { testChargeTarget = card }
            )
        }
    }

    if (showCreateDialog) {
        CreateOrLinkCardDialog(
            onDismiss = { showCreateDialog = false },
            onCreateVirtual = { label, mode, limit, merchant, useVisa ->
                onCreateCard(label, mode, limit, merchant, useVisa)
                showCreateDialog = false
            },
            onLinkReal = { label, pan, exp, cvv, limit ->
                onLinkRealCard(label, pan, exp, cvv, limit)
                showCreateDialog = false
            }
        )
    }

    testChargeTarget?.let { card ->
        TestCardChargeDialog(
            card = card,
            onDismiss = { testChargeTarget = null },
            onConfirm = { merchant, amount ->
                onChargeCard(card.id, merchant, amount)
                testChargeTarget = null
            }
        )
    }
}

@Composable
private fun GhostCardGlassItem(
    card: GhostCard,
    nowMillis: Long,
    onToggleFreeze: () -> Unit,
    onDelete: () -> Unit,
    onCopyPan: () -> Unit,
    onTestCharge: () -> Unit
) {
    val p = LocalAetherPalette.current
    var revealDetails by remember(card.id) { mutableStateOf(false) }
    val network = remember(card.pan) { CardGenerator.detectNetwork(card.pan) }
    val (dynamicCvv, remainingSec) = remember(card.cvvSeed, nowMillis / 1000L) {
        CardGenerator.computeRotatingCvv(card.cvvSeed, nowMillis)
    }

    val modeLabel = if (card.isRealLinkedCard) {
        "VAULT · $network"
    } else {
        when (card.mode) {
            GhostCardMode.SINGLE_USE_BURNER -> "SIM · BURNER 1X"
            GhostCardMode.MERCHANT_LOCKED -> "SIM · MERCHANT"
            GhostCardMode.BUDGET_CAPPED -> "SIM · $network"
        }
    }

    val statusColor = when {
        card.isBurned -> p.negative
        card.isFrozen -> p.warning
        card.isRealLinkedCard -> p.accent
        else -> p.positive
    }

    val cardBrush = Brush.linearGradient(
        colors = if (p.isDark) {
            listOf(Color(0xFF151C2C), Color(0xFF0D121E), Color(0xFF1B273A))
        } else {
            listOf(Color(0xFFFFFFFF), Color(0xFFEAF1FB), Color(0xFFDFEBF9))
        }
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(cardBrush)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(p.glassBorderTop, p.glassBorderBottom)),
                shape = RoundedCornerShape(28.dp)
            )
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = card.label,
                    color = p.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        card.isRealLinkedCard -> "$network · Disimpan di Keystore AES-256-GCM"
                        card.lockedMerchant != null -> "Terkunci: ${card.lockedMerchant} · $network"
                        else -> "$network · Local Sandbox Card"
                    },
                    color = p.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            GlassBadge(
                text = when {
                    card.isBurned -> "HANGUS"
                    card.isFrozen -> "FROZEN"
                    else -> modeLabel
                },
                color = statusColor
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = CardGenerator.formatPan(card.pan, masked = !revealDetails),
            style = TextStyle(
                color = p.textPrimary,
                fontSize = 19.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("VALID THRU", color = p.textMuted, fontSize = 9.sp, letterSpacing = 1.sp)
                Text(card.expiry, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Column {
                Text(
                    text = if (card.isRealLinkedCard) "CVV / CVC" else "ROTATING CVV",
                    color = p.textMuted,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = if (card.isRealLinkedCard) {
                        if (revealDetails) (card.staticCvv ?: "•••") else "•••"
                    } else if (revealDetails && !card.isBurned) {
                        "$dynamicCvv · ${Formatters.formatCountdown(remainingSec.toLong())}"
                    } else {
                        "••• · ${Formatters.formatCountdown(remainingSec.toLong())}"
                    },
                    color = p.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("LIMIT TERPAKAI", color = p.textMuted, fontSize = 9.sp, letterSpacing = 1.sp)
                Text(
                    text = "${Formatters.formatIdr(card.spentIdr)} / ${Formatters.formatIdr(card.limitIdr)}",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val progress = (card.spentIdr.toFloat() / card.limitIdr.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        LinearProgressIndicator(
            progress = { progress },
            color = if (progress > 0.85f) p.negative else p.accent,
            trackColor = p.divider,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(100.dp))
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallCardAction(
                label = if (revealDetails) "Sembunyi" else "Lihat",
                icon = if (revealDetails) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                onClick = { revealDetails = !revealDetails },
                modifier = Modifier.weight(1f)
            )
            SmallCardAction(
                label = if (card.isFrozen) "Aktifkan" else "Bekukan",
                icon = Icons.Rounded.AcUnit,
                onClick = onToggleFreeze,
                modifier = Modifier.weight(1f)
            )
            SmallCardAction(
                label = "Salin",
                icon = Icons.Rounded.ContentCopy,
                onClick = onCopyPan,
                modifier = Modifier.weight(1f)
            )
            SmallCardAction(
                label = if (card.isRealLinkedCard) "Hapus" else "Uji Bayar",
                icon = if (card.isRealLinkedCard) Icons.Rounded.DeleteOutline else Icons.Rounded.Bolt,
                onClick = if (card.isRealLinkedCard) onDelete else onTestCharge,
                modifier = Modifier.weight(1f)
            )
        }

        if (card.isBurned) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onDelete, modifier = Modifier.align(Alignment.End)) {
                Text("Hapus Kartu Hangus", color = p.negative, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SmallCardAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalAetherPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(p.glassFillTop)
            .border(0.75.dp, p.glassBorderTop.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = p.textPrimary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.height(3.dp))
        Text(label, color = p.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CreateOrLinkCardDialog(
    onDismiss: () -> Unit,
    onCreateVirtual: (String, GhostCardMode, Long, String?, Boolean) -> Unit,
    onLinkReal: (String, String, String, String, Long) -> Unit
) {
    val p = LocalAetherPalette.current
    var tab by remember { mutableIntStateOf(0) } // 0 = Virtual Sim, 1 = Link Real Card/VCC

    var label by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf("500000") }
    var merchant by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(GhostCardMode.SINGLE_USE_BURNER) }
    var useVisa by remember { mutableStateOf(true) }

    var realPan by remember { mutableStateOf("") }
    var realExp by remember { mutableStateOf("") }
    var realCvv by remember { mutableStateOf("") }
    val panValid = remember(realPan) { realPan.length >= 13 && CardGenerator.isValidLuhn(realPan) }
    val panNetwork = remember(realPan) { CardGenerator.detectNetwork(realPan) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.backgroundSecondary,
        title = { Text("Tambah Kartu", color = p.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Virtual Sim", 1 to "Kartu Asli / VCC").forEach { (idx, title) ->
                        val active = tab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) p.accentSoft else p.glassFillBottom)
                                .border(0.8.dp, if (active) p.accent else p.divider, RoundedCornerShape(10.dp))
                                .clickable { tab = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(title, color = if (active) p.accent else p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(if (tab == 0) "Nama Kartu (mis. Checkout)" else "Label (mis. Jenius / Jago VCC)") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )

                if (tab == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(true to "VISA", false to "MASTERCARD").forEach { (isV, lbl) ->
                            val active = useVisa == isV
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) p.accentSoft else p.glassFillBottom)
                                    .border(0.8.dp, if (active) p.accent else p.divider, RoundedCornerShape(10.dp))
                                    .clickable { useVisa = isV }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = if (active) p.accent else p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            GhostCardMode.SINGLE_USE_BURNER to "Burner 1x",
                            GhostCardMode.MERCHANT_LOCKED to "Merchant",
                            GhostCardMode.BUDGET_CAPPED to "Budget"
                        ).forEach { (m, txt) ->
                            val active = mode == m
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) p.accentSoft else p.glassFillBottom)
                                    .border(0.8.dp, if (active) p.accent else p.divider, RoundedCornerShape(10.dp))
                                    .clickable { mode = m }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(txt, color = if (active) p.accent else p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (mode == GhostCardMode.MERCHANT_LOCKED) {
                        OutlinedTextField(
                            value = merchant,
                            onValueChange = { merchant = it },
                            label = { Text("Merchant Diizinkan (mis. Netflix)") },
                            singleLine = true,
                            colors = glassTextFieldColors(),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = realPan,
                        onValueChange = { realPan = it.filter { c -> c.isDigit() }.take(19) },
                        label = { Text("Nomor Kartu 16-Digit ($panNetwork)") },
                        supportingText = {
                            if (realPan.length >= 13) {
                                Text(
                                    text = if (panValid) "Luhn Valid · $panNetwork" else "Checksum Luhn tidak valid",
                                    color = if (panValid) p.positive else p.negative,
                                    fontSize = 11.sp
                                )
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = glassTextFieldColors(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = realExp,
                            onValueChange = { raw ->
                                val d = raw.filter { it.isDigit() }.take(4)
                                realExp = if (d.length > 2) "${d.take(2)}/${d.drop(2)}" else d
                            },
                            label = { Text("MM/YY") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = glassTextFieldColors(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = realCvv,
                            onValueChange = { realCvv = it.filter { c -> c.isDigit() }.take(4) },
                            label = { Text("CVV") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = glassTextFieldColors(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = limit,
                    onValueChange = { limit = it.filter { c -> c.isDigit() }.take(10) },
                    label = { Text("Batas Budget Tracking (IDR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val lim = limit.toLongOrNull() ?: 500_000L
                if (tab == 0) {
                    onCreateVirtual(label, mode, lim, merchant, useVisa)
                } else {
                    onLinkReal(label, realPan, realExp, realCvv, lim)
                }
            }) {
                Text(if (tab == 0) "Terbitkan" else "Simpan Vault", color = p.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = p.textMuted)
            }
        }
    )
}

@Composable
private fun TestCardChargeDialog(
    card: GhostCard,
    onDismiss: () -> Unit,
    onConfirm: (String, Long) -> Unit
) {
    val p = LocalAetherPalette.current
    var merchant by remember { mutableStateOf(card.lockedMerchant?.substringBefore("/")?.trim() ?: "Tokopedia") }
    var amount by remember { mutableStateOf("125000") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.backgroundSecondary,
        title = { Text("Simulasi Transaksi Kartu", color = p.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Uji proteksi Merchant Lock, Limit Cap, dan Auto-Burn secara langsung di dalam Aether.",
                    color = p.textSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Nama Merchant") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() }.take(10) },
                    label = { Text("Nominal Tagihan (IDR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(merchant, amount.toLongOrNull() ?: 0L)
            }) {
                Text("Proses Tagihan", color = p.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = p.textMuted)
            }
        }
    )
}
