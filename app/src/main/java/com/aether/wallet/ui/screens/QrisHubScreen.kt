package com.aether.wallet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.wallet.domain.engine.ParsedQris
import com.aether.wallet.domain.engine.QrisEngine
import com.aether.wallet.domain.model.*
import com.aether.wallet.ui.components.*
import com.aether.wallet.ui.theme.LocalAetherPalette
import kotlinx.coroutines.delay

@Composable
fun QrisHubScreen(
    state: WalletState,
    isPolling: Boolean,
    initialTab: Int = 0,
    onCreateDeposit: (Long) -> Unit,
    onPollNow: () -> Unit,
    onSimulateSandboxPaid: () -> Unit,
    onCancelDeposit: () -> Unit,
    onPayQris: (ParsedQris, Long, String) -> Unit,
    onSaveOrderKuotaConfig: (OrderKuotaConfig) -> Unit,
    onTestOrderKuota: () -> Unit,
    onCopySensitive: (String, String) -> Unit,
    onSaveQrisToGallery: () -> Unit
) {
    val p = LocalAetherPalette.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var scannedPayload by remember { mutableStateOf("") }

    if (showCameraScanner) {
        QrisScannerOverlay(
            onScannedPayload = { payload ->
                scannedPayload = payload
                showCameraScanner = false
                selectedTab = 1
            },
            onClose = { showCameraScanner = false }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(modifier = Modifier.statusBarsPadding()) {
                Text(
                    text = "QRIS HUB",
                    color = p.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.2.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OrderKuota & QRIS",
                        color = p.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    GlassBadge(
                        text = if (state.orderKuotaConfig.sandboxMode) "SANDBOX" else "LIVE API",
                        color = if (state.orderKuotaConfig.sandboxMode) p.warning else p.positive
                    )
                }
            }
        }

        // iOS Segmented Control
        item {
            val labels = listOf("Deposit", "Scan & Pay", "API OrderKuota")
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
            0 -> item {
                DepositOrderKuotaSection(
                    state = state,
                    isPolling = isPolling,
                    onCreateDeposit = onCreateDeposit,
                    onPollNow = onPollNow,
                    onSimulateSandboxPaid = onSimulateSandboxPaid,
                    onCancelDeposit = onCancelDeposit,
                    onCopySensitive = onCopySensitive,
                    onSaveQrisToGallery = onSaveQrisToGallery
                )
            }

            1 -> item {
                ScanAndPaySection(
                    scannedPayload = scannedPayload,
                    onPayloadChanged = { scannedPayload = it },
                    onOpenCamera = { showCameraScanner = true },
                    onPayQris = { parsed, amt, note ->
                        onPayQris(parsed, amt, note)
                        scannedPayload = ""
                    }
                )
            }

            2 -> item {
                OrderKuotaConfigSection(
                    config = state.orderKuotaConfig,
                    onSave = onSaveOrderKuotaConfig,
                    onTest = onTestOrderKuota
                )
            }
        }
    }
}

@Composable
private fun DepositOrderKuotaSection(
    state: WalletState,
    isPolling: Boolean,
    onCreateDeposit: (Long) -> Unit,
    onPollNow: () -> Unit,
    onSimulateSandboxPaid: () -> Unit,
    onCancelDeposit: () -> Unit,
    onCopySensitive: (String, String) -> Unit,
    onSaveQrisToGallery: () -> Unit
) {
    val p = LocalAetherPalette.current
    val active = state.activeDeposit
    var customAmount by remember { mutableStateOf("50000") }

    if (active == null) {
        LiquidGlassCard(elevated = true, cornerRadius = 26.dp) {
            Text(
                text = "Deposit Otomatis via QRIS OrderKuota",
                color = p.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Mengubah Static QRIS OrderKuota menjadi Dynamic QRIS EMVCo (CRC-16) dengan verifikasi mutasi otomatis.",
                color = p.textSecondary,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            val presets = listOf(25_000L, 50_000L, 100_000L, 250_000L, 500_000L, 1_000_000L)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { preset ->
                            val selected = customAmount == preset.toString()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) p.accentSoft else p.glassFillBottom)
                                    .border(
                                        0.9.dp,
                                        if (selected) p.accent else p.glassBorderTop.copy(alpha = 0.4f),
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { customAmount = preset.toString() }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = Formatters.formatIdr(preset),
                                    color = if (selected) p.accent else p.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = customAmount,
                onValueChange = { v -> customAmount = v.filter { it.isDigit() }.take(10) },
                label = { Text("Nominal Deposit (IDR)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = glassTextFieldColors(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            LiquidPillButton(
                text = "Generate Dynamic QRIS",
                icon = Icons.Rounded.QrCode2,
                onClick = {
                    val amt = customAmount.toLongOrNull() ?: 0L
                    onCreateDeposit(amt)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        var remainingSec by remember(active.id) {
            mutableLongStateOf(((active.expiresAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
        }
        LaunchedEffect(active.id, active.status) {
            while (active.status == DepositStatus.AWAITING_PAYMENT) {
                remainingSec = ((active.expiresAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        }

        LiquidGlassCard(elevated = true, cornerRadius = 28.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Tagihan ${active.id}",
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (active.uniqueCode > 0) {
                            "${Formatters.formatIdr(active.baseAmountIdr)} + kode unik ${active.uniqueCode}"
                        } else {
                            "Nominal pas tanpa kode unik"
                        },
                        color = p.textMuted,
                        fontSize = 12.sp
                    )
                }
                GlassBadge(
                    text = when (active.status) {
                        DepositStatus.CONFIRMED -> "LUNAS"
                        DepositStatus.EXPIRED -> "EXPIRED"
                        DepositStatus.CANCELLED -> "BATAL"
                        DepositStatus.AWAITING_PAYMENT -> Formatters.formatCountdown(remainingSec)
                    },
                    color = when (active.status) {
                        DepositStatus.CONFIRMED -> p.positive
                        DepositStatus.EXPIRED, DepositStatus.CANCELLED -> p.negative
                        DepositStatus.AWAITING_PAYMENT -> p.accent
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val parsed = remember(active.dynamicQrisPayload) { QrisEngine.parseQris(active.dynamicQrisPayload) }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QrisQrCodeCard(
                    payload = active.dynamicQrisPayload,
                    merchantLabel = parsed.merchantName,
                    amountLabel = Formatters.formatIdr(active.totalAmountIdr)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = active.lastPollMessage,
                color = if (active.status == DepositStatus.CONFIRMED) p.positive else p.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (active.status == DepositStatus.AWAITING_PAYMENT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidPillButton(
                        text = if (isPolling) "Cek..." else "Cek Mutasi",
                        icon = Icons.Rounded.Sync,
                        primary = false,
                        enabled = !isPolling,
                        onClick = onPollNow,
                        modifier = Modifier.weight(1f)
                    )
                    LiquidPillButton(
                        text = "Simpan Galeri",
                        icon = Icons.Rounded.Download,
                        primary = false,
                        onClick = onSaveQrisToGallery,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassBadge(
                        text = "Screenshot Diizinkan di Halaman Ini",
                        color = p.positive
                    )
                    TextButton(onClick = { onCopySensitive("QRIS Payload", active.dynamicQrisPayload) }) {
                        Text("Copy String", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (state.orderKuotaConfig.sandboxMode) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LiquidPillButton(
                        text = "Simulasikan Bayar Masuk (Sandbox)",
                        icon = Icons.Rounded.Bolt,
                        primary = true,
                        onClick = onSimulateSandboxPaid,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onCancelDeposit,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Batalkan Deposit", color = p.negative, fontSize = 13.sp)
                }
            } else {
                LiquidPillButton(
                    text = "Buat Deposit Baru",
                    icon = Icons.Rounded.Add,
                    onClick = onCancelDeposit,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ScanAndPaySection(
    scannedPayload: String,
    onPayloadChanged: (String) -> Unit,
    onOpenCamera: () -> Unit,
    onPayQris: (ParsedQris, Long, String) -> Unit
) {
    val p = LocalAetherPalette.current
    val parsed = remember(scannedPayload) {
        if (scannedPayload.isBlank()) null else QrisEngine.parseQris(scannedPayload)
    }
    var payAmount by remember(parsed?.amountIdr) {
        mutableStateOf(parsed?.amountIdr?.toString() ?: "")
    }
    var note by remember { mutableStateOf("") }

    LiquidGlassCard(elevated = true, cornerRadius = 26.dp) {
        Text(
            text = "Scan & Bayar QRIS EMVCo",
            color = p.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Verifikasi otomatis CRC-16/CCITT-FALSE, nama merchant, kota, dan NMID sebelum pembayaran.",
            color = p.textSecondary,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidPillButton(
                text = "Buka Kamera",
                icon = Icons.Rounded.QrCodeScanner,
                primary = true,
                onClick = onOpenCamera,
                modifier = Modifier.weight(1f)
            )
            LiquidPillButton(
                text = "Demo QRIS",
                icon = Icons.Rounded.AutoAwesome,
                primary = false,
                onClick = {
                    val sample = QrisEngine.convertStaticToDynamic(
                        QrisEngine.DEFAULT_SANDBOX_STATIC_QRIS,
                        45_000L
                    )
                    onPayloadChanged(sample)
                },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = scannedPayload,
            onValueChange = onPayloadChanged,
            label = { Text("Atau tempel string QRIS EMVCo") },
            maxLines = 3,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (parsed != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(p.glassFillBottom)
                    .border(0.85.dp, p.glassBorderTop.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(parsed.merchantName, color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    GlassBadge(
                        text = if (parsed.isCrcValid) "CRC-16 VALID" else "CRC INVALID",
                        color = if (parsed.isCrcValid) p.positive else p.negative
                    )
                }
                Text("Kota: ${parsed.merchantCity} · ${if (parsed.isDynamic) "Dynamic QRIS" else "Static QRIS"}", color = p.textSecondary, fontSize = 12.sp)
                parsed.nmid?.let { Text("NMID: $it", color = p.textMuted, fontSize = 11.sp) }

                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = payAmount,
                    onValueChange = { v -> payAmount = v.filter { it.isDigit() }.take(10) },
                    label = { Text("Nominal Bayar (IDR)") },
                    enabled = parsed.amountIdr == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan (opsional)") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                LiquidPillButton(
                    text = "Bayar Sekarang",
                    icon = Icons.Rounded.CheckCircle,
                    enabled = parsed.isValidEmv && parsed.isCrcValid && (payAmount.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        onPayQris(parsed, payAmount.toLongOrNull() ?: 0L, note)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun OrderKuotaConfigSection(
    config: OrderKuotaConfig,
    onSave: (OrderKuotaConfig) -> Unit,
    onTest: () -> Unit
) {
    val p = LocalAetherPalette.current
    var mode by remember(config) { mutableStateOf(config.mode) }
    var sandboxMode by remember(config) { mutableStateOf(config.sandboxMode) }
    var useUniqueCode by remember(config) { mutableStateOf(config.useUniqueCode) }
    var merchantId by remember(config) { mutableStateOf(config.merchantId) }
    var apiKey by remember(config) { mutableStateOf(config.apiKey) }
    var authUsername by remember(config) { mutableStateOf(config.authUsername) }
    var authToken by remember(config) { mutableStateOf(config.authToken) }
    var customBridgeUrl by remember(config) { mutableStateOf(config.customBridgeUrl) }
    var staticQris by remember(config) { mutableStateOf(config.staticQrisPayload) }
    var certPin by remember(config) { mutableStateOf(config.certPinSha256) }

    LiquidGlassCard(elevated = true, cornerRadius = 26.dp) {
        Text(
            text = "Konfigurasi API OrderKuota",
            color = p.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Seluruh kredensial disimpan terenkripsi menggunakan Hardware Android Keystore AES-256-GCM.",
            color = p.textSecondary,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Sandbox Mode", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Matikan untuk polling mutasi Live OrderKuota", color = p.textMuted, fontSize = 11.sp)
            }
            Switch(checked = sandboxMode, onCheckedChange = { sandboxMode = it })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Kode Unik Otomatis (+101..999)", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Wajib aktif agar auto-matching mutasi akurat 100%", color = p.textMuted, fontSize = 11.sp)
            }
            Switch(checked = useUniqueCode, onCheckedChange = { useUniqueCode = it })
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("Endpoint Gateway", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val modes = listOf(
                OrderKuotaMode.OKECONNECT_GATEWAY to "OkeConnect",
                OrderKuotaMode.ORDERKUOTA_DIRECT_V2 to "Direct v2",
                OrderKuotaMode.CUSTOM_H2H_BRIDGE to "Custom H2H"
            )
            modes.forEach { (m, label) ->
                val active = mode == m
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) p.accentSoft else p.glassFillBottom)
                        .border(0.85.dp, if (active) p.accent else p.glassBorderTop.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .clickable { mode = m }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) p.accent else p.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (mode) {
            OrderKuotaMode.OKECONNECT_GATEWAY -> {
                OutlinedTextField(
                    value = merchantId,
                    onValueChange = { merchantId = it },
                    label = { Text("Merchant ID OkeConnect (contoh: OK123456)") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key OkeConnect") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OrderKuotaMode.ORDERKUOTA_DIRECT_V2 -> {
                OutlinedTextField(
                    value = authUsername,
                    onValueChange = { authUsername = it },
                    label = { Text("OrderKuota Auth Username") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = authToken,
                    onValueChange = { authToken = it },
                    label = { Text("OrderKuota Auth Token (accountId:hash)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OrderKuotaMode.CUSTOM_H2H_BRIDGE -> {
                OutlinedTextField(
                    value = customBridgeUrl,
                    onValueChange = { customBridgeUrl = it },
                    label = { Text("HTTPS Bridge URL (HMAC-SHA256 Signed)") },
                    singleLine = true,
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Bridge Shared Secret / API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = glassTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = staticQris,
            onValueChange = { staticQris = it },
            label = { Text("String QRIS Statis Merchant OrderKuota") },
            maxLines = 3,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = certPin,
            onValueChange = { certPin = it },
            label = { Text("SPKI SHA-256 Cert Pin (opsional, anti-MITM)") },
            singleLine = true,
            colors = glassTextFieldColors(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidPillButton(
                text = "Simpan Vault",
                icon = Icons.Rounded.Save,
                primary = true,
                onClick = {
                    onSave(
                        OrderKuotaConfig(
                            mode = mode,
                            merchantId = merchantId,
                            apiKey = apiKey,
                            authUsername = authUsername,
                            authToken = authToken,
                            customBridgeUrl = customBridgeUrl,
                            staticQrisPayload = staticQris,
                            useUniqueCode = useUniqueCode,
                            sandboxMode = sandboxMode,
                            certPinSha256 = certPin
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            )
            LiquidPillButton(
                text = "Test API",
                icon = Icons.Rounded.NetworkCheck,
                primary = false,
                onClick = onTest,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun glassTextFieldColors(): TextFieldColors {
    val p = LocalAetherPalette.current
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = p.textPrimary,
        unfocusedTextColor = p.textPrimary,
        disabledTextColor = p.textSecondary,
        focusedBorderColor = p.accent,
        unfocusedBorderColor = p.glassBorderTop.copy(alpha = 0.45f),
        focusedLabelColor = p.accent,
        unfocusedLabelColor = p.textMuted,
        cursorColor = p.accent
    )
}
