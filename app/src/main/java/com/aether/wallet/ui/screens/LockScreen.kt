package com.aether.wallet.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.wallet.ui.components.GlassBadge
import com.aether.wallet.ui.theme.LocalAetherPalette
import com.aether.wallet.ui.viewmodel.AuthUiState

@Composable
fun LockScreen(
    authState: AuthUiState,
    biometricEnabled: Boolean,
    onSetupPin: (String) -> Unit,
    onSubmitPin: (String) -> Unit,
    onRequestBiometric: () -> Unit
) {
    val p = LocalAetherPalette.current
    var enteredPin by remember { mutableStateOf("") }
    var firstSetupPin by remember { mutableStateOf<String?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val isSetup = !authState.isPinConfigured
    val isLockedOut = authState.lockoutSecondsRemaining > 0L

    LaunchedEffect(authState.errorMessage) {
        if (authState.errorMessage != null) {
            enteredPin = ""
        }
    }

    fun handleDigit(digit: String) {
        if (isLockedOut || enteredPin.length >= 6) return
        localError = null
        val updated = enteredPin + digit
        enteredPin = updated
        if (updated.length == 6) {
            if (isSetup) {
                if (firstSetupPin == null) {
                    firstSetupPin = updated
                    enteredPin = ""
                } else if (firstSetupPin == updated) {
                    onSetupPin(updated)
                    enteredPin = ""
                    firstSetupPin = null
                } else {
                    localError = "Konfirmasi PIN tidak cocok. Ulangi dari awal."
                    firstSetupPin = null
                    enteredPin = ""
                }
            } else {
                onSubmitPin(updated)
                enteredPin = ""
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Header emblem & status
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.verticalGradient(listOf(p.glassElevatedTop, p.glassFillBottom)))
                    .border(
                        1.dp,
                        Brush.verticalGradient(listOf(p.glassBorderTop, p.glassBorderBottom)),
                        RoundedCornerShape(22.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSetup) Icons.Rounded.Shield else Icons.Rounded.Lock,
                    contentDescription = "Aether Vault",
                    tint = p.accent,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "AETHER",
                color = p.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            AnimatedContent(
                targetState = when {
                    isLockedOut -> "Brute-Force Shield (${authState.lockoutSecondsRemaining}d)"
                    isSetup && firstSetupPin == null -> "Buat 6-Digit Master PIN"
                    isSetup && firstSetupPin != null -> "Konfirmasi 6-Digit Master PIN"
                    else -> "Masukkan PIN Vault Anda"
                },
                label = "pinTitle"
            ) { title ->
                Text(
                    text = title,
                    color = if (isLockedOut) p.warning else p.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            GlassBadge(
                text = "AES-256-GCM · PBKDF2 120K",
                color = p.accent
            )

            Spacer(modifier = Modifier.height(26.dp))

            // 6-dot glass PIN indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(6) { idx ->
                    val filled = idx < enteredPin.length
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (filled) p.textPrimary else Color.Transparent)
                            .border(
                                width = 1.4.dp,
                                color = if (filled) p.textPrimary else p.textMuted.copy(alpha = 0.6f),
                                shape = CircleShape
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val shownError = localError ?: authState.errorMessage
            Text(
                text = shownError ?: if (isSetup) {
                    "PIN dienkripsi dengan Android Keystore Hardware."
                } else {
                    "Dilindungi Anti-Tapjacking & RASP Shield"
                },
                color = if (shownError != null) p.negative else p.textMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.heightIn(min = 20.dp)
            )
        }

        // Translucent iOS-like Circular Glass Keypad
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    row.forEach { d ->
                        GlassKeypadButton(
                            label = d,
                            enabled = !isLockedOut,
                            onClick = { handleDigit(d) }
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isSetup && biometricEnabled) {
                    GlassKeypadIconButton(
                        icon = Icons.Rounded.Fingerprint,
                        contentDescription = "Biometrik",
                        tint = p.accent,
                        enabled = !isLockedOut,
                        onClick = onRequestBiometric
                    )
                } else {
                    Spacer(modifier = Modifier.size(72.dp))
                }

                GlassKeypadButton(
                    label = "0",
                    enabled = !isLockedOut,
                    onClick = { handleDigit("0") }
                )

                GlassKeypadIconButton(
                    icon = Icons.Rounded.Backspace,
                    contentDescription = "Hapus",
                    tint = p.textSecondary,
                    enabled = enteredPin.isNotEmpty() && !isLockedOut,
                    onClick = {
                        if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun GlassKeypadButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val p = LocalAetherPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 550f),
        label = "keyScale"
    )

    Box(
        modifier = Modifier
            .size(72.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(p.glassElevatedTop, p.glassFillBottom)))
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(listOf(p.glassBorderTop, p.glassBorderBottom)),
                shape = CircleShape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) p.textPrimary else p.textMuted,
            fontSize = 26.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun GlassKeypadIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val p = LocalAetherPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 550f),
        label = "keyIconScale"
    )

    Box(
        modifier = Modifier
            .size(72.dp)
            .scale(scale)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else p.textMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(28.dp)
        )
    }
}
