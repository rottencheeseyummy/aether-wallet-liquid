package com.aether.wallet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.wallet.domain.model.AuditSeverity
import com.aether.wallet.domain.model.SecurityTelemetry
import com.aether.wallet.domain.model.WalletState
import com.aether.wallet.ui.components.*
import com.aether.wallet.ui.theme.LocalAetherPalette
import com.aether.wallet.ui.viewmodel.AuthUiState

@Composable
fun SecurityCenterScreen(
    state: WalletState,
    authState: AuthUiState,
    telemetry: SecurityTelemetry?,
    onRunScan: () -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleWipeOnMaxFail: (Boolean) -> Unit,
    onSetAutoLockSeconds: (Int) -> Unit,
    onSetDuressPin: (String) -> Unit,
    onClearDuressPin: () -> Unit,
    onEmergencyWipe: () -> Unit
) {
    val p = LocalAetherPalette.current
    var showDuressDialog by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    val score = telemetry?.score ?: 100
    val scoreColor = when {
        score >= 85 -> p.positive
        score >= 60 -> p.warning
        else -> p.negative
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
                        text = "CYBER DEFENSE",
                        color = p.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.2.sp
                    )
                    Text(
                        text = "Security Command",
                        color = p.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                LiquidPillButton(
                    text = "Scan RASP",
                    icon = Icons.Rounded.Radar,
                    primary = false,
                    onClick = onRunScan
                )
            }
        }

        // Security Score Hero Glass Card
        item {
            LiquidGlassCard(elevated = true, cornerRadius = 28.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        GlassBadge(
                            text = if (score >= 85) "HARDENED" else if (score >= 60) "ELEVATED RISK" else "COMPROMISED",
                            color = scoreColor
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Postur Keamanan $score/100",
                            color = p.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Keystore AES-256-GCM · TLS 1.3 · Anti-Frida · Hash Ledger",
                            color = p.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(scoreColor.copy(alpha = 0.14f))
                            .border(2.dp, scoreColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$score",
                            color = scoreColor,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                telemetry?.let { t ->
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "APK Cert SHA-256: ${t.apkCertSha256.take(35)}...",
                        color = p.textMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // RASP Telemetry Checks
        item {
            LiquidGlassCard(cornerRadius = 24.dp) {
                Text("RASP Live Telemetry", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))
                val checks = telemetry?.checks.orEmpty()
                checks.forEach { check ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (check.passed) Icons.Rounded.VerifiedUser else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (check.passed) p.positive else p.warning,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(check.title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(check.detail, color = p.textMuted, fontSize = 11.sp)
                        }
                        GlassBadge(
                            text = if (check.passed) "OK" else "ALERT",
                            color = if (check.passed) p.positive else p.warning
                        )
                    }
                }
            }
        }

        // Duress / Panic Decoy Vault Card
        item {
            LiquidGlassCard(cornerRadius = 24.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Duress Panic PIN (Decoy Vault)", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Jika dipaksa membuka dompet, masukkan Duress PIN untuk membuka dompet umpan bersaldo kecil tanpa menyentuh aset asli Anda.",
                            color = p.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidPillButton(
                        text = if (authState.isDuressConfigured) "Ubah Duress PIN" else "Aktifkan Duress PIN",
                        icon = Icons.Rounded.Security,
                        primary = true,
                        onClick = { showDuressDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                    if (authState.isDuressConfigured) {
                        LiquidPillButton(
                            text = "Matikan",
                            icon = Icons.Rounded.DeleteOutline,
                            primary = false,
                            onClick = onClearDuressPin,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                }
            }
        }

        // Hardening Controls
        item {
            LiquidGlassCard(cornerRadius = 24.dp) {
                Text("Hardening & Session Controls", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))

                SecurityToggleRow(
                    title = "Anti-Screenshot & Screen Record",
                    subtitle = "Aktifkan FLAG_SECURE & samarkan preview recent apps",
                    checked = state.settings.flagSecureEnabled,
                    onCheckedChange = onToggleFlagSecure
                )
                SecurityToggleRow(
                    title = "Biometric Hardware Unlock",
                    subtitle = "Fingerprint / Face ID untuk akses cepat",
                    checked = state.settings.biometricEnabled,
                    onCheckedChange = onToggleBiometric
                )
                SecurityToggleRow(
                    title = "Self-Destruct Wipe (10x PIN Salah)",
                    subtitle = "Hapus kriptografis seluruh vault jika terjadi brute-force ekstrem",
                    checked = state.settings.wipeAfterMaxFailedPin,
                    onCheckedChange = onToggleWipeOnMaxFail
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("Auto-Lock Saat Background", color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Instan", 30 to "30d", 60 to "1m", 300 to "5m").forEach { (sec, lbl) ->
                        val active = state.settings.autoLockSeconds == sec
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) p.accentSoft else p.glassFillBottom)
                                .border(0.8.dp, if (active) p.accent else p.divider, RoundedCornerShape(10.dp))
                                .clickable { onSetAutoLockSeconds(sec) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (active) p.accent else p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                TextButton(
                    onClick = { showWipeConfirm = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Emergency Cryptographic Wipe", color = p.negative, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Security Audit Log
        item {
            Text(
                text = "Audit Trail Keamanan",
                color = p.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        items(state.auditLogs.take(15), key = { it.id }) { log ->
            val sevColor = when (log.severity) {
                AuditSeverity.INFO -> p.accent
                AuditSeverity.WARNING -> p.warning
                AuditSeverity.CRITICAL -> p.negative
            }
            LiquidGlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(13.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(log.event, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(log.detail, color = p.textMuted, fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Formatters.formatShortDate(log.timestampMillis),
                        color = sevColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    if (showDuressDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDuressDialog = false },
            containerColor = p.backgroundSecondary,
            title = { Text("Atur 6-Digit Duress PIN", color = p.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "PIN ini harus berbeda dari Master PIN. Saat dimasukkan di layar kunci, dompet akan membuka Decoy Wallet tanpa mengubah aset asli.",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("6-Digit Duress PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = glassTextFieldColors(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetDuressPin(pin)
                    showDuressDialog = false
                }) {
                    Text("Simpan", color = p.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDuressDialog = false }) { Text("Batal", color = p.textMuted) }
            }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            containerColor = p.backgroundSecondary,
            title = { Text("Emergency Cryptographic Wipe?", color = p.negative, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Menimpa seluruh berkas terenkripsi dengan random bytes dan mereset Vault ke kondisi pabrik.",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showWipeConfirm = false
                    onEmergencyWipe()
                }) {
                    Text("Wipe Sekarang", color = p.negative, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("Batal", color = p.textMuted) }
            }
        )
    }
}

@Composable
private fun SecurityToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val p = LocalAetherPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = p.textMuted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
