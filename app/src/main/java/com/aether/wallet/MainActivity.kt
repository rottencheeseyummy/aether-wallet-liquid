package com.aether.wallet

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.wallet.domain.model.ThemeMode
import com.aether.wallet.ui.components.LiquidAmbientBackdrop
import com.aether.wallet.ui.components.LiquidGlassNavBar
import com.aether.wallet.ui.components.NavTabItem
import com.aether.wallet.ui.screens.*
import com.aether.wallet.ui.theme.AetherTheme
import com.aether.wallet.ui.theme.LocalAetherPalette
import com.aether.wallet.ui.viewmodel.WalletViewModel
import kotlinx.coroutines.delay

class MainActivity : FragmentActivity() {

    private val viewModel: WalletViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Hardened UI: Anti-Tapjacking + Anti-Screenshot enabled at launch
        window.decorView.filterTouchesWhenObscured = true
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        setContent {
            val state by viewModel.walletState.collectAsStateWithLifecycle()
            val auth by viewModel.authState.collectAsStateWithLifecycle()
            val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
            val toast by viewModel.toastMessage.collectAsStateWithLifecycle()
            val isPolling by viewModel.isPollingDeposit.collectAsStateWithLifecycle()
            var currentRoute by remember { mutableStateOf("home") }

            // Dynamic FLAG_SECURE: Allow screenshots ONLY on the QRIS page so users can pay via Gallery,
            // while strictly blocking screenshots on Lock Screen, Home, Ghost Cards, Vaults & Shield!
            val shouldBlockScreenshots = state.settings.flagSecureEnabled && (!auth.isUnlocked || currentRoute != "qris")
            LaunchedEffect(shouldBlockScreenshots) {
                if (shouldBlockScreenshots) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(state.settings.themeMode) {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                val lightIcons = state.settings.themeMode == ThemeMode.PEARL_GLASS
                controller.isAppearanceLightStatusBars = lightIcons
                controller.isAppearanceLightNavigationBars = lightIcons
            }

            // Auto-dismiss Liquid Glass Toast
            LaunchedEffect(toast) {
                if (toast != null) {
                    delay(3200L)
                    viewModel.clearToast()
                }
            }

            AetherTheme(mode = state.settings.themeMode) {
                LiquidAmbientBackdrop {
                    Crossfade(targetState = auth.isUnlocked, label = "authGate") { unlocked ->
                        if (!unlocked) {
                            LockScreen(
                                authState = auth,
                                biometricEnabled = state.settings.biometricEnabled && canUseBiometrics(),
                                onSetupPin = { viewModel.setupInitialPin(it) },
                                onSubmitPin = { viewModel.submitPin(it) },
                                onRequestBiometric = { promptBiometricUnlock() }
                            )
                        } else {
                            MainWalletShell(
                                viewModel = viewModel,
                                state = state,
                                auth = auth,
                                telemetry = telemetry,
                                isPolling = isPolling,
                                currentRoute = currentRoute,
                                onRouteChange = { currentRoute = it }
                            )
                        }
                    }

                    // Minimalist floating Liquid Glass Toast notification
                    AnimatedVisibility(
                        visible = toast != null,
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 12.dp, start = 22.dp, end = 22.dp)
                    ) {
                        val p = LocalAetherPalette.current
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(p.backgroundSecondary.copy(alpha = 0.96f), p.background.copy(alpha = 0.96f))
                                    )
                                )
                                .border(0.9.dp, p.glassBorderTop, RoundedCornerShape(100.dp))
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = toast.orEmpty(),
                                color = p.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun canUseBiometrics(): Boolean {
        val bm = BiometricManager.from(this)
        val res = bm.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        return res == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun promptBiometricUnlock() {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    viewModel.onBiometricSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Buka Aether Vault")
            .setSubtitle("Verifikasi biometrik perangkat untuk akses saldo terenkripsi")
            .setNegativeButtonText("Gunakan PIN")
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun MainWalletShell(
    viewModel: WalletViewModel,
    state: com.aether.wallet.domain.model.WalletState,
    auth: com.aether.wallet.ui.viewmodel.AuthUiState,
    telemetry: com.aether.wallet.domain.model.SecurityTelemetry?,
    isPolling: Boolean,
    currentRoute: String,
    onRouteChange: (String) -> Unit
) {
    var qrisInitialTab by remember { mutableIntStateOf(0) }
    var vaultInitialTab by remember { mutableIntStateOf(0) }

    val tabs = remember {
        listOf(
            NavTabItem("home", "Home", Icons.Rounded.Home),
            NavTabItem("qris", "QRIS", Icons.Rounded.QrCode2),
            NavTabItem("cards", "Cards", Icons.Rounded.CreditCard),
            NavTabItem("vaults", "Vaults", Icons.Rounded.Savings),
            NavTabItem("shield", "Shield", Icons.Rounded.Shield)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(targetState = currentRoute, label = "mainTab") { route ->
            when (route) {
                "home" -> HomeScreen(
                    state = state,
                    telemetry = telemetry,
                    onNavigateDeposit = {
                        qrisInitialTab = 0
                        onRouteChange("qris")
                    },
                    onNavigateScan = {
                        qrisInitialTab = 1
                        onRouteChange("qris")
                    },
                    onNavigateTransfer = {
                        vaultInitialTab = 1
                        onRouteChange("vaults")
                    },
                    onNavigateCards = { onRouteChange("cards") },
                    onNavigateSecurity = { onRouteChange("shield") },
                    onToggleStealth = { viewModel.toggleStealthBalances() },
                    onToggleTheme = { viewModel.toggleTheme() },
                    onCycleCurrency = { viewModel.cycleSecondaryCurrency() },
                    onLockNow = { viewModel.lockWalletNow() }
                )

                "qris" -> QrisHubScreen(
                    state = state,
                    isPolling = isPolling,
                    initialTab = qrisInitialTab,
                    onCreateDeposit = { viewModel.createQrisDeposit(it) },
                    onPollNow = { viewModel.pollOrderKuotaNow() },
                    onSimulateSandboxPaid = { viewModel.simulateSandboxDepositPaid() },
                    onCancelDeposit = { viewModel.cancelActiveDeposit() },
                    onPayQris = { parsed, amt, note -> viewModel.payParsedQris(parsed, amt, note) },
                    onSaveOrderKuotaConfig = { viewModel.updateOrderKuotaConfig(it) },
                    onTestOrderKuota = { viewModel.testOrderKuotaConnection() },
                    onCopySensitive = { lbl, secret -> viewModel.copySensitiveToClipboard(lbl, secret) },
                    onSaveQrisToGallery = { viewModel.saveActiveQrisToGallery() }
                )

                "cards" -> CardsScreen(
                    state = state,
                    onCreateCard = { lbl, mode, lim, merch, visa -> viewModel.createGhostCard(lbl, mode, lim, merch, visa) },
                    onLinkRealCard = { lbl, pan, exp, cvv, lim -> viewModel.linkRealVaultCard(lbl, pan, exp, cvv, lim) },
                    onToggleFreeze = { viewModel.toggleGhostCardFreeze(it) },
                    onDeleteCard = { viewModel.deleteGhostCard(it) },
                    onChargeCard = { id, merch, amt -> viewModel.chargeGhostCard(id, merch, amt) },
                    onCopySensitive = { lbl, secret -> viewModel.copySensitiveToClipboard(lbl, secret) }
                )

                "vaults" -> VaultsAndSocialScreen(
                    state = state,
                    initialTab = vaultInitialTab,
                    onCreateVault = { name, target, lockDays, icon -> viewModel.createVault(name, target, lockDays, icon) },
                    onMoveToVault = { id, amt -> viewModel.moveFundsToVault(id, amt) },
                    onWithdrawFromVault = { id, amt -> viewModel.withdrawFromVault(id, amt) },
                    onToggleAutoRule = { viewModel.toggleAutoRule(it) },
                    onSendTransfer = { rec, amt, note -> viewModel.sendP2pTransfer(rec, amt, note) },
                    onCreateSplit = { title, total, names -> viewModel.createSplitBill(title, total, names) },
                    onMarkSplitPaid = { id, idx -> viewModel.markSplitParticipantPaid(id, idx) },
                    onCreateEscrow = { title, party, amt, code -> viewModel.createEscrow(title, party, amt, code) },
                    onReleaseEscrow = { id, code -> viewModel.releaseEscrow(id, code) },
                    onRefundEscrow = { viewModel.refundEscrow(it) }
                )

                "shield" -> SecurityCenterScreen(
                    state = state,
                    authState = auth,
                    telemetry = telemetry,
                    onRunScan = { viewModel.runSecurityScan() },
                    onToggleFlagSecure = { viewModel.toggleFlagSecure(it) },
                    onToggleBiometric = { viewModel.toggleBiometric(it) },
                    onToggleWipeOnMaxFail = { viewModel.toggleWipeOnMaxFail(it) },
                    onSetAutoLockSeconds = { viewModel.setAutoLockSeconds(it) },
                    onSetDuressPin = { viewModel.setDuressPin(it) },
                    onClearDuressPin = { viewModel.clearDuressPin() },
                    onEmergencyWipe = { viewModel.emergencyWipeVault() }
                )
            }
        }

        LiquidGlassNavBar(
            tabs = tabs,
            selectedRoute = currentRoute,
            onSelect = { onRouteChange(it) },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
