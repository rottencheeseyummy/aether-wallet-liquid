package com.aether.wallet.ui.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.PersistableBundle
import android.provider.MediaStore
import com.aether.wallet.ui.components.Formatters
import com.aether.wallet.ui.components.renderExportableQrisCardBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aether.wallet.data.orderkuota.MutasiFetchResult
import com.aether.wallet.data.orderkuota.OrderKuotaClient
import com.aether.wallet.data.repository.WalletRepository
import com.aether.wallet.domain.engine.CardGenerator
import com.aether.wallet.domain.engine.LedgerIntegrity
import com.aether.wallet.domain.engine.ParsedQris
import com.aether.wallet.domain.engine.QrisEngine
import com.aether.wallet.domain.model.*
import com.aether.wallet.security.AuthManager
import com.aether.wallet.security.CryptoVault
import com.aether.wallet.security.PinVerifyOutcome
import com.aether.wallet.security.SecurityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.util.UUID

data class AuthUiState(
    val isPinConfigured: Boolean = false,
    val isDuressConfigured: Boolean = false,
    val isUnlocked: Boolean = false,
    val isDuressSession: Boolean = false,
    val errorMessage: String? = null,
    val lockoutSecondsRemaining: Long = 0L
)

class WalletViewModel(application: Application) : AndroidViewModel(application) {

    private val cryptoVault = CryptoVault(application)
    private val authManager = AuthManager(cryptoVault)
    private val repository = WalletRepository(cryptoVault)
    private val securityGuard = SecurityGuard(application)
    private val orderKuotaClient = OrderKuotaClient()
    private val secureRandom = SecureRandom()

    private val _walletState = MutableStateFlow(WalletState())
    val walletState: StateFlow<WalletState> = _walletState.asStateFlow()

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _telemetry = MutableStateFlow<SecurityTelemetry?>(null)
    val telemetry: StateFlow<SecurityTelemetry?> = _telemetry.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isPollingDeposit = MutableStateFlow(false)
    val isPollingDeposit: StateFlow<Boolean> = _isPollingDeposit.asStateFlow()

    private var depositPollingJob: Job? = null
    private var lockoutTimerJob: Job? = null
    private var clipboardClearJob: Job? = null
    private var backgroundTimestampMillis: Long = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val configured = authManager.isPinConfigured()
            val duressConfigured = authManager.isDuressPinConfigured()
            val lockSecs = authManager.getLockoutRemainingSeconds()
            val loaded = repository.loadState()
            _walletState.value = loaded
            _authState.value = AuthUiState(
                isPinConfigured = configured,
                isDuressConfigured = duressConfigured,
                isUnlocked = false,
                lockoutSecondsRemaining = lockSecs
            )
            if (lockSecs > 0L) startLockoutCountdown()
            runSecurityScanInternal(loaded.transactions)
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    private fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    // -------------------------------------------------------------------------
    // Authentication, Biometrics, Duress Decoy & Session Lock
    // -------------------------------------------------------------------------

    fun setupInitialPin(pin: String) {
        if (pin.length != 6 || !pin.all { it.isDigit() }) {
            _authState.update { it.copy(errorMessage = "PIN wajib 6 digit angka.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            authManager.setPrimaryPin(pin)
            val state = repository.loadState()
            val updated = appendAudit(
                state,
                "Master PIN Configured",
                "PBKDF2-HMAC-SHA256 (120k iter) + Hardware Keystore AES-256-GCM aktif.",
                AuditSeverity.INFO
            )
            persistIfRealSession(updated)
            _walletState.value = updated
            _authState.value = AuthUiState(
                isPinConfigured = true,
                isDuressConfigured = authManager.isDuressPinConfigured(),
                isUnlocked = true,
                isDuressSession = false
            )
            showToast("Aether Vault terkunci & siap digunakan")
        }
    }

    fun submitPin(pin: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val wipeEnabled = _walletState.value.settings.wipeAfterMaxFailedPin
            val result = authManager.verifyPin(pin, wipeEnabled)
            when (result.outcome) {
                PinVerifyOutcome.SUCCESS_REAL_WALLET -> {
                    val realState = repository.loadState()
                    val updated = appendAudit(realState, "PIN Auth Success", "Sesi terenkripsi dibuka.", AuditSeverity.INFO)
                    repository.saveState(updated)
                    _walletState.value = updated
                    _authState.update {
                        it.copy(
                            isUnlocked = true,
                            isDuressSession = false,
                            errorMessage = null,
                            lockoutSecondsRemaining = 0L
                        )
                    }
                    runSecurityScanInternal(updated.transactions)
                }

                PinVerifyOutcome.SUCCESS_DURESS_DECOY -> {
                    // Silently open plausible Decoy Wallet without altering real encrypted vault!
                    val decoy = repository.createDecoyState()
                    _walletState.value = decoy
                    _authState.update {
                        it.copy(
                            isUnlocked = true,
                            isDuressSession = true,
                            errorMessage = null,
                            lockoutSecondsRemaining = 0L
                        )
                    }
                    runSecurityScanInternal(decoy.transactions)
                }

                PinVerifyOutcome.WRONG_PIN -> {
                    val logged = appendAudit(
                        _walletState.value,
                        "Failed PIN Attempt",
                        "Percobaan PIN salah. Sisa sebelum lockout: ${result.remainingAttemptsBeforeLock}.",
                        AuditSeverity.WARNING
                    )
                    if (!_authState.value.isDuressSession) repository.saveState(logged)
                    _walletState.value = logged
                    _authState.update {
                        it.copy(errorMessage = "PIN salah (${result.remainingAttemptsBeforeLock}x lagi sebelum terkunci)")
                    }
                }

                PinVerifyOutcome.LOCKED_OUT -> {
                    _authState.update {
                        it.copy(
                            errorMessage = "Brute-force shield aktif. Tunggu ${result.lockedSecondsRemaining}d.",
                            lockoutSecondsRemaining = result.lockedSecondsRemaining
                        )
                    }
                    startLockoutCountdown()
                }

                PinVerifyOutcome.WIPE_TRIGGERED -> {
                    emergencyWipeVault()
                }
            }
        }
    }

    fun onBiometricSuccess() {
        viewModelScope.launch(Dispatchers.IO) {
            val realState = repository.loadState()
            val updated = appendAudit(realState, "Biometric Auth", "Hardware BiometricPrompt terverifikasi.", AuditSeverity.INFO)
            repository.saveState(updated)
            _walletState.value = updated
            _authState.update {
                it.copy(isUnlocked = true, isDuressSession = false, errorMessage = null)
            }
            runSecurityScanInternal(updated.transactions)
        }
    }

    fun setDuressPin(pin: String) {
        if (pin.length != 6 || !pin.all { it.isDigit() }) {
            showToast("Duress PIN wajib 6 digit angka")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = authManager.setDuressPin(pin)
            if (!ok) {
                showToast("Duress PIN tidak boleh sama dengan PIN utama")
            } else {
                _authState.update { it.copy(isDuressConfigured = true) }
                updateRealState {
                    appendAudit(it, "Duress Panic PIN Armed", "Decoy Wallet siap jika terjadi pemaksaan.", AuditSeverity.INFO)
                }
                showToast("Duress Panic PIN aktif")
            }
        }
    }

    fun clearDuressPin() {
        viewModelScope.launch(Dispatchers.IO) {
            authManager.clearDuressPin()
            _authState.update { it.copy(isDuressConfigured = false) }
            showToast("Duress PIN dinonaktifkan")
        }
    }

    fun lockWalletNow() {
        depositPollingJob?.cancel()
        _authState.update { it.copy(isUnlocked = false, errorMessage = null) }
    }

    fun onAppBackgrounded() {
        backgroundTimestampMillis = System.currentTimeMillis()
    }

    fun onAppResumed() {
        if (!_authState.value.isUnlocked) return
        val elapsedSec = (System.currentTimeMillis() - backgroundTimestampMillis) / 1000L
        val limit = _walletState.value.settings.autoLockSeconds
        if (backgroundTimestampMillis > 0L && elapsedSec >= limit) {
            lockWalletNow()
        }
    }

    fun emergencyWipeVault() {
        viewModelScope.launch(Dispatchers.IO) {
            depositPollingJob?.cancel()
            repository.wipeAll()
            val fresh = repository.createSeedState()
            repository.saveState(fresh)
            _walletState.value = fresh
            _authState.value = AuthUiState(
                isPinConfigured = false,
                isDuressConfigured = false,
                isUnlocked = false,
                errorMessage = "Vault di-wipe secara kriptografis."
            )
        }
    }

    private fun startLockoutCountdown() {
        lockoutTimerJob?.cancel()
        lockoutTimerJob = viewModelScope.launch {
            while (true) {
                val rem = authManager.getLockoutRemainingSeconds()
                _authState.update { it.copy(lockoutSecondsRemaining = rem) }
                if (rem <= 0L) {
                    _authState.update { it.copy(errorMessage = null) }
                    break
                }
                delay(1000L)
            }
        }
    }

    // -------------------------------------------------------------------------
    // RASP Security Scan & Settings
    // -------------------------------------------------------------------------

    fun runSecurityScan() {
        viewModelScope.launch(Dispatchers.IO) {
            runSecurityScanInternal(_walletState.value.transactions)
            showToast("RASP Security Scan selesai")
        }
    }

    private fun runSecurityScanInternal(transactions: List<TransactionRecord>) {
        val result = securityGuard.runFullScan(transactions)
        _telemetry.value = result
    }

    fun toggleTheme() {
        updateRealState { s ->
            val next = if (s.settings.themeMode == ThemeMode.OBSIDIAN_GLASS) {
                ThemeMode.PEARL_GLASS
            } else {
                ThemeMode.OBSIDIAN_GLASS
            }
            s.copy(settings = s.settings.copy(themeMode = next))
        }
    }

    fun toggleStealthBalances() {
        updateRealState { s ->
            s.copy(settings = s.settings.copy(stealthHideBalances = !s.settings.stealthHideBalances))
        }
    }

    fun cycleSecondaryCurrency() {
        val order = listOf("USD", "SGD", "JPY")
        updateRealState { s ->
            val idx = order.indexOf(s.settings.preferredDisplayCurrency)
            val next = order[(idx + 1) % order.size]
            s.copy(settings = s.settings.copy(preferredDisplayCurrency = next))
        }
    }

    fun toggleFlagSecure(enabled: Boolean) {
        updateRealState { s ->
            val next = s.copy(settings = s.settings.copy(flagSecureEnabled = enabled))
            appendAudit(
                next,
                if (enabled) "Anti-Screenshot Enabled" else "Anti-Screenshot Relaxed",
                "FLAG_SECURE diubah oleh Operator.",
                if (enabled) AuditSeverity.INFO else AuditSeverity.WARNING
            )
        }
    }

    fun toggleBiometric(enabled: Boolean) {
        updateRealState { s -> s.copy(settings = s.settings.copy(biometricEnabled = enabled)) }
    }

    fun toggleWipeOnMaxFail(enabled: Boolean) {
        updateRealState { s -> s.copy(settings = s.settings.copy(wipeAfterMaxFailedPin = enabled)) }
    }

    fun setAutoLockSeconds(seconds: Int) {
        updateRealState { s -> s.copy(settings = s.settings.copy(autoLockSeconds = seconds)) }
    }

    /**
     * Copies sensitive data with Android 13+ EXTRA_IS_SENSITIVE and auto-scrubs clipboard after 30s.
     */
    fun copySensitiveToClipboard(label: String, secretValue: String) {
        val ctx = getApplication<Application>()
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, secretValue)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        cm.setPrimaryClip(clip)
        showToast("$label disalin (auto-hapus dalam 30 detik)")

        clipboardClearJob?.cancel()
        clipboardClearJob = viewModelScope.launch {
            delay(30_000L)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    cm.clearPrimaryClip()
                } else {
                    cm.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            } catch (_: Exception) {
                // ignore
            }
        }
    }

    // -------------------------------------------------------------------------
    // OrderKuota QRIS Deposit & Auto-Mutasi Polling
    // -------------------------------------------------------------------------

    fun updateOrderKuotaConfig(config: OrderKuotaConfig) {
        updateRealState { s ->
            val updated = s.copy(orderKuotaConfig = config)
            appendAudit(
                updated,
                "OrderKuota API Updated",
                "Mode: ${config.mode.name} · Sandbox: ${config.sandboxMode}",
                AuditSeverity.INFO
            )
        }
        showToast("Konfigurasi OrderKuota tersimpan di Keystore")
    }

    fun testOrderKuotaConnection() {
        viewModelScope.launch {
            val cfg = _walletState.value.orderKuotaConfig
            if (cfg.sandboxMode) {
                showToast("Sandbox Mode aktif · Siap uji deposit QRIS instan")
                return@launch
            }
            _isPollingDeposit.value = true
            val res = orderKuotaClient.fetchQrisMutations(cfg)
            _isPollingDeposit.value = false
            when (res) {
                is MutasiFetchResult.Success -> showToast("Koneksi sukses: ${res.rawSummary}")
                is MutasiFetchResult.Error -> showToast(res.message)
            }
        }
    }

    fun createQrisDeposit(baseAmountIdr: Long) {
        if (baseAmountIdr < 1_000L) {
            showToast("Minimal deposit Rp 1.000")
            return
        }
        val state = _walletState.value
        val cfg = state.orderKuotaConfig
        val uniqueCode = if (cfg.useUniqueCode) 101 + secureRandom.nextInt(898) else 0
        val total = baseAmountIdr + uniqueCode

        val dynamicQris = try {
            QrisEngine.convertStaticToDynamic(
                staticQris = cfg.staticQrisPayload.ifBlank { QrisEngine.DEFAULT_SANDBOX_STATIC_QRIS },
                amountIdr = total
            )
        } catch (e: Exception) {
            showToast(e.message ?: "Static QRIS OrderKuota tidak valid")
            return
        }

        val now = System.currentTimeMillis()
        val deposit = PendingDeposit(
            id = "DEP-${UUID.randomUUID().toString().take(8).uppercase()}",
            baseAmountIdr = baseAmountIdr,
            uniqueCode = uniqueCode,
            totalAmountIdr = total,
            dynamicQrisPayload = dynamicQris,
            createdAtMillis = now,
            expiresAtMillis = now + 10 * 60_000L, // 10 minutes
            status = DepositStatus.AWAITING_PAYMENT,
            lastPollMessage = if (cfg.sandboxMode) {
                "Sandbox siap · Scan atau klik 'Simulasikan Bayar' untuk uji verifikasi"
            } else {
                "Auto-polling mutasi OrderKuota tiap 5 detik..."
            }
        )

        updateRealState { s -> s.copy(activeDeposit = deposit) }
        startDepositAutoPolling()
    }

    fun cancelActiveDeposit() {
        depositPollingJob?.cancel()
        _isPollingDeposit.value = false
        updateRealState { s -> s.copy(activeDeposit = null) }
    }

    fun saveActiveQrisToGallery() {
        val active = _walletState.value.activeDeposit ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val parsed = QrisEngine.parseQris(active.dynamicQrisPayload)
                val bmp = renderExportableQrisCardBitmap(
                    payload = active.dynamicQrisPayload,
                    merchantLabel = parsed.merchantName,
                    amountLabel = Formatters.formatIdr(active.totalAmountIdr)
                ) ?: run {
                    showToast("Gagal membuat gambar QRIS")
                    return@launch
                }

                val resolver = getApplication<Application>().contentResolver
                val fileName = "Aether_QRIS_${active.id}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AetherQRIS")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri == null) {
                    showToast("Gagal menyimpan ke Galeri")
                    return@launch
                }
                resolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                showToast("QRIS tersimpan di Galeri (Pictures/AetherQRIS)")
            } catch (e: Exception) {
                showToast("Gagal simpan QRIS: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    fun pollOrderKuotaNow() {
        viewModelScope.launch {
            checkPendingDepositOnce()
        }
    }

    fun simulateSandboxDepositPaid() {
        val pending = _walletState.value.activeDeposit ?: return
        if (pending.status != DepositStatus.AWAITING_PAYMENT) return
        val mockReff = "OK-SBX-${System.currentTimeMillis().toString().takeLast(8)}"
        confirmDepositMatch(pending, mockReff, "BCA Mobile (Sandbox)")
    }

    private fun startDepositAutoPolling() {
        depositPollingJob?.cancel()
        depositPollingJob = viewModelScope.launch {
            while (true) {
                val active = _walletState.value.activeDeposit ?: break
                if (active.status != DepositStatus.AWAITING_PAYMENT) break
                val now = System.currentTimeMillis()
                if (now >= active.expiresAtMillis) {
                    updateRealState { s ->
                        s.copy(
                            activeDeposit = s.activeDeposit?.copy(
                                status = DepositStatus.EXPIRED,
                                lastPollMessage = "QRIS kedaluwarsa. Buat deposit baru."
                            )
                        )
                    }
                    break
                }

                if (!_walletState.value.orderKuotaConfig.sandboxMode) {
                    checkPendingDepositOnce()
                }
                delay(5_000L)
            }
        }
    }

    private suspend fun checkPendingDepositOnce() {
        val state = _walletState.value
        val pending = state.activeDeposit ?: return
        if (pending.status != DepositStatus.AWAITING_PAYMENT) return
        val cfg = state.orderKuotaConfig
        if (cfg.sandboxMode) {
            updateRealState { s ->
                s.copy(
                    activeDeposit = s.activeDeposit?.copy(
                        lastCheckedMillis = System.currentTimeMillis(),
                        lastPollMessage = "Sandbox Mode aktif · Gunakan tombol simulasi atau aktifkan Live OrderKuota."
                    )
                )
            }
            return
        }

        _isPollingDeposit.value = true
        val res = orderKuotaClient.fetchQrisMutations(cfg)
        _isPollingDeposit.value = false

        when (res) {
            is MutasiFetchResult.Error -> {
                updateRealState { s ->
                    s.copy(
                        activeDeposit = s.activeDeposit?.copy(
                            lastCheckedMillis = System.currentTimeMillis(),
                            lastPollMessage = res.message
                        )
                    )
                }
            }

            is MutasiFetchResult.Success -> {
                val match = res.items.firstOrNull { item ->
                    item.isCredit &&
                        item.amountIdr == pending.totalAmountIdr &&
                        !state.consumedIssuerRefs.contains(item.issuerReff)
                }
                if (match != null) {
                    confirmDepositMatch(pending, match.issuerReff, match.issuerName)
                } else {
                    updateRealState { s ->
                        s.copy(
                            activeDeposit = s.activeDeposit?.copy(
                                lastCheckedMillis = System.currentTimeMillis(),
                                lastPollMessage = "Terhubung (${res.items.size} mutasi) · Menunggu nominal Rp ${pending.totalAmountIdr}..."
                            )
                        )
                    }
                }
            }
        }
    }

    private fun confirmDepositMatch(pending: PendingDeposit, issuerReff: String, issuerName: String) {
        depositPollingJob?.cancel()
        _isPollingDeposit.value = false

        updateRealState { s ->
            var next = appendSignedTransaction(
                state = s,
                title = "Deposit QRIS OrderKuota",
                subtitle = "$issuerName · Reff $issuerReff",
                amountIdr = pending.totalAmountIdr,
                type = TxType.QRIS_DEPOSIT,
                category = TxCategory.DEPOSIT,
                referenceId = issuerReff
            )
            next = next.copy(
                consumedIssuerRefs = next.consumedIssuerRefs + issuerReff,
                activeDeposit = pending.copy(
                    status = DepositStatus.CONFIRMED,
                    matchedIssuerReff = issuerReff,
                    matchedIssuerName = issuerName,
                    lastCheckedMillis = System.currentTimeMillis(),
                    lastPollMessage = "Terverifikasi lunas via $issuerName"
                )
            )
            // Execute Auto-Sweep rules triggered on QRIS Deposit
            val sweepRules = next.autoRules.filter {
                it.enabled &&
                    it.trigger == AutoRuleTrigger.ON_QRIS_DEPOSIT_SWEEP &&
                    pending.totalAmountIdr >= it.minTriggerAmountIdr
            }
            for (rule in sweepRules) {
                val sweepAmount = (pending.totalAmountIdr * rule.percentage) / 100L
                val vault = next.vaults.firstOrNull { it.id == rule.targetVaultId }
                if (vault != null && sweepAmount > 0L && next.mainBalanceIdr >= sweepAmount) {
                    next = appendSignedTransaction(
                        state = next,
                        title = "Auto-Sweep · ${vault.name}",
                        subtitle = "${rule.percentage}% dari deposit QRIS",
                        amountIdr = -sweepAmount,
                        type = TxType.AUTO_SWEEP,
                        category = TxCategory.VAULT,
                        referenceId = "SWP-${pending.id}"
                    ).copy(
                        vaults = next.vaults.map { v ->
                            if (v.id == vault.id) v.copy(balanceIdr = v.balanceIdr + sweepAmount) else v
                        }
                    )
                }
            }
            appendAudit(
                next,
                "QRIS Deposit Verified",
                "Nominal Rp ${pending.totalAmountIdr} terkonfirmasi ($issuerReff).",
                AuditSeverity.INFO
            )
        }
        showToast("Deposit Rp ${pending.totalAmountIdr} berhasil masuk!")
    }

    // -------------------------------------------------------------------------
    // QRIS Scan & Pay
    // -------------------------------------------------------------------------

    fun payParsedQris(parsed: ParsedQris, amountIdr: Long, note: String) {
        if (amountIdr <= 0L) {
            showToast("Nominal pembayaran harus lebih dari Rp 0")
            return
        }
        if (amountIdr > _walletState.value.mainBalanceIdr) {
            showToast("Saldo utama tidak mencukupi")
            return
        }
        updateRealState { s ->
            var next = appendSignedTransaction(
                state = s,
                title = parsed.merchantName,
                subtitle = buildString {
                    append("QRIS · ${parsed.merchantCity}")
                    if (note.isNotBlank()) append(" · $note")
                },
                amountIdr = -amountIdr,
                type = TxType.QRIS_PAYMENT,
                category = TxCategory.DINING,
                referenceId = parsed.nmid ?: "QR-${UUID.randomUUID().toString().take(8).uppercase()}"
            )
            next = applySpareChangeRoundup(next, amountIdr)
            next
        }
        showToast("Pembayaran QRIS ke ${parsed.merchantName} berhasil")
    }

    private fun applySpareChangeRoundup(state: WalletState, spendAmountIdr: Long): WalletState {
        val rule = state.autoRules.firstOrNull {
            it.enabled && it.trigger == AutoRuleTrigger.ON_SPEND_ROUNDUP_10K
        } ?: return state
        val remainder = spendAmountIdr % 10_000L
        if (remainder == 0L) return state
        val roundup = 10_000L - remainder
        val vault = state.vaults.firstOrNull { it.id == rule.targetVaultId } ?: return state
        if (state.mainBalanceIdr < roundup) return state

        return appendSignedTransaction(
            state = state,
            title = "Roundup · ${vault.name}",
            subtitle = "Auto-nabung receh pembulatan 10k",
            amountIdr = -roundup,
            type = TxType.AUTO_SWEEP,
            category = TxCategory.VAULT,
            referenceId = "RND-${System.currentTimeMillis().toString().takeLast(6)}"
        ).copy(
            vaults = state.vaults.map { v ->
                if (v.id == vault.id) v.copy(balanceIdr = v.balanceIdr + roundup) else v
            }
        )
    }

    // -------------------------------------------------------------------------
    // Ghost Cards (Disposable Virtual Cards)
    // -------------------------------------------------------------------------

    fun createGhostCard(
        label: String,
        mode: GhostCardMode,
        limitIdr: Long,
        lockedMerchant: String?,
        useVisaBin: Boolean = true
    ) {
        val cleanLabel = label.trim().ifBlank { "Aether Ghost Card" }
        val bin = if (useVisaBin) CardGenerator.VISA_VIRTUAL_BIN else CardGenerator.MASTERCARD_VIRTUAL_BIN
        val card = GhostCard(
            id = "GC-${UUID.randomUUID().toString().take(6).uppercase()}",
            label = cleanLabel,
            mode = mode,
            pan = CardGenerator.generateLuhnPan(bin),
            expiry = CardGenerator.generateExpiry(if (mode == GhostCardMode.SINGLE_USE_BURNER) 1 else 3),
            cvvSeed = CardGenerator.generateCvvSeed(),
            limitIdr = limitIdr.coerceAtLeast(10_000L),
            lockedMerchant = lockedMerchant?.trim()?.ifBlank { null },
            createdAtMillis = System.currentTimeMillis(),
            isRealLinkedCard = false
        )
        updateRealState { s ->
            val next = s.copy(ghostCards = listOf(card) + s.ghostCards)
            appendAudit(next, "Ghost Card Issued", "${card.label} (${card.mode.name})", AuditSeverity.INFO)
        }
        showToast("Ghost Card '${card.label}' diterbitkan")
    }

    fun linkRealVaultCard(
        label: String,
        rawPan: String,
        expiry: String,
        cvv: String,
        limitIdr: Long
    ) {
        val cleanPan = rawPan.filter { it.isDigit() }
        if (!CardGenerator.isValidLuhn(cleanPan)) {
            showToast("Nomor kartu tidak valid (gagal cek Luhn). Periksa ulang digit kartu Anda.")
            return
        }
        val cleanExp = expiry.trim()
        if (!Regex("^(0[1-9]|1[0-2])/\\d{2}$").matches(cleanExp)) {
            showToast("Format masa berlaku wajib MM/YY (contoh 08/28)")
            return
        }
        val cleanCvv = cvv.filter { it.isDigit() }
        if (cleanCvv.length !in 3..4) {
            showToast("CVV/CVC wajib 3 atau 4 digit")
            return
        }
        val card = GhostCard(
            id = "VC-${UUID.randomUUID().toString().take(6).uppercase()}",
            label = label.trim().ifBlank { "${CardGenerator.detectNetwork(cleanPan)} Vault Card" },
            mode = GhostCardMode.BUDGET_CAPPED,
            pan = cleanPan,
            expiry = cleanExp,
            cvvSeed = CardGenerator.generateCvvSeed(),
            limitIdr = limitIdr.coerceAtLeast(100_000L),
            createdAtMillis = System.currentTimeMillis(),
            isRealLinkedCard = true,
            staticCvv = cleanCvv
        )
        updateRealState { s ->
            val next = s.copy(ghostCards = listOf(card) + s.ghostCards)
            appendAudit(
                next,
                "Vault Card Linked",
                "${CardGenerator.detectNetwork(cleanPan)} •••• ${cleanPan.takeLast(4)} disimpan terenkripsi AES-256-GCM.",
                AuditSeverity.INFO
            )
        }
        showToast("Kartu asli disimpan terenkripsi di Keystore Vault")
    }

    fun toggleGhostCardFreeze(cardId: String) {
        updateRealState { s ->
            s.copy(
                ghostCards = s.ghostCards.map { c ->
                    if (c.id == cardId) c.copy(isFrozen = !c.isFrozen) else c
                }
            )
        }
    }

    fun deleteGhostCard(cardId: String) {
        updateRealState { s ->
            s.copy(ghostCards = s.ghostCards.filterNot { it.id == cardId })
        }
        showToast("Ghost Card dihancurkan permanen")
    }

    fun chargeGhostCard(cardId: String, merchantName: String, amountIdr: Long) {
        val state = _walletState.value
        val card = state.ghostCards.firstOrNull { it.id == cardId } ?: return
        if (card.isBurned) {
            showToast("Kartu sudah hangus (Single-Use Burner)")
            return
        }
        if (card.isFrozen) {
            showToast("Transaksi ditolak: Kartu sedang dibekukan (Frozen)")
            return
        }
        if (card.mode == GhostCardMode.MERCHANT_LOCKED && !card.lockedMerchant.isNullOrBlank()) {
            val allowed = card.lockedMerchant.split("/").any {
                merchantName.contains(it.trim(), ignoreCase = true)
            }
            if (!allowed) {
                updateRealState { s ->
                    appendAudit(
                        s,
                        "Ghost Card Blocked",
                        "Merchant '$merchantName' ditolak oleh lock '${card.lockedMerchant}'.",
                        AuditSeverity.WARNING
                    )
                }
                showToast("Ditolak! Kartu terkunci khusus untuk ${card.lockedMerchant}")
                return
            }
        }
        if (card.spentIdr + amountIdr > card.limitIdr) {
            showToast("Ditolak! Melebihi limit kartu (${card.limitIdr})")
            return
        }
        if (amountIdr > state.mainBalanceIdr) {
            showToast("Saldo utama tidak mencukupi")
            return
        }

        val willBurn = card.mode == GhostCardMode.SINGLE_USE_BURNER
        updateRealState { s ->
            var next = appendSignedTransaction(
                state = s,
                title = merchantName.ifBlank { "Online Merchant" },
                subtitle = "Ghost Card •••• ${card.pan.takeLast(4)}${if (willBurn) " · Auto-Burned" else ""}",
                amountIdr = -amountIdr,
                type = TxType.CARD_CHARGE,
                category = TxCategory.SUBSCRIPTION,
                referenceId = "GC-${UUID.randomUUID().toString().take(8).uppercase()}",
                recurringCandidate = !willBurn
            )
            next = next.copy(
                ghostCards = next.ghostCards.map { c ->
                    if (c.id == cardId) {
                        c.copy(spentIdr = c.spentIdr + amountIdr, isBurned = willBurn)
                    } else c
                }
            )
            applySpareChangeRoundup(next, amountIdr)
        }
        showToast(if (willBurn) "Pembayaran sukses · Burner Card otomatis dimusnahkan!" else "Pembayaran Ghost Card berhasil")
    }

    // -------------------------------------------------------------------------
    // Liquid Vaults & Auto-Rules
    // -------------------------------------------------------------------------

    fun createVault(name: String, targetIdr: Long, lockDays: Int, iconKey: String) {
        val unlockTs = if (lockDays > 0) System.currentTimeMillis() + lockDays * 86_400_000L else null
        val vault = LiquidVault(
            id = "VLT-${UUID.randomUUID().toString().take(6).uppercase()}",
            name = name.trim().ifBlank { "New Vault" },
            iconKey = iconKey,
            balanceIdr = 0L,
            targetIdr = targetIdr.coerceAtLeast(100_000L),
            unlockTimestampMillis = unlockTs,
            apyEstimatePercent = if (lockDays > 0) 5.5 else 4.2
        )
        updateRealState { s -> s.copy(vaults = s.vaults + vault) }
        showToast("Vault '${vault.name}' dibuat")
    }

    fun moveFundsToVault(vaultId: String, amountIdr: Long) {
        if (amountIdr <= 0L) return
        val state = _walletState.value
        val vault = state.vaults.firstOrNull { it.id == vaultId } ?: return
        if (amountIdr > state.mainBalanceIdr) {
            showToast("Saldo utama tidak mencukupi")
            return
        }
        updateRealState { s ->
            appendSignedTransaction(
                state = s,
                title = "Top-Up Vault · ${vault.name}",
                subtitle = "Pemindahan ke Liquid Vault",
                amountIdr = -amountIdr,
                type = TxType.VAULT_MOVE,
                category = TxCategory.VAULT,
                referenceId = "VM-${UUID.randomUUID().toString().take(6).uppercase()}"
            ).copy(
                vaults = s.vaults.map { v ->
                    if (v.id == vaultId) v.copy(balanceIdr = v.balanceIdr + amountIdr) else v
                }
            )
        }
        showToast("Dana dipindahkan ke ${vault.name}")
    }

    fun withdrawFromVault(vaultId: String, amountIdr: Long) {
        if (amountIdr <= 0L) return
        val state = _walletState.value
        val vault = state.vaults.firstOrNull { it.id == vaultId } ?: return
        if (vault.isTimeLocked(System.currentTimeMillis())) {
            showToast("Vault terkunci Time-Lock sampai tanggal jatuh tempo!")
            return
        }
        if (amountIdr > vault.balanceIdr) {
            showToast("Saldo vault tidak mencukupi")
            return
        }
        updateRealState { s ->
            appendSignedTransaction(
                state = s,
                title = "Tarik Vault · ${vault.name}",
                subtitle = "Kembali ke Saldo Utama",
                amountIdr = amountIdr,
                type = TxType.VAULT_MOVE,
                category = TxCategory.VAULT,
                referenceId = "VW-${UUID.randomUUID().toString().take(6).uppercase()}"
            ).copy(
                vaults = s.vaults.map { v ->
                    if (v.id == vaultId) v.copy(balanceIdr = v.balanceIdr - amountIdr) else v
                }
            )
        }
        showToast("Dana ditarik ke Saldo Utama")
    }

    fun toggleAutoRule(ruleId: String) {
        updateRealState { s ->
            s.copy(
                autoRules = s.autoRules.map { r ->
                    if (r.id == ruleId) r.copy(enabled = !r.enabled) else r
                }
            )
        }
    }

    // -------------------------------------------------------------------------
    // Transfer, Smart Split Bill & P2P Escrow
    // -------------------------------------------------------------------------

    fun sendP2pTransfer(recipient: String, amountIdr: Long, note: String) {
        val cleanRecipient = recipient.trim()
        if (cleanRecipient.isBlank() || amountIdr <= 0L) {
            showToast("Masukkan penerima & nominal valid")
            return
        }
        if (amountIdr > _walletState.value.mainBalanceIdr) {
            showToast("Saldo utama tidak mencukupi")
            return
        }
        updateRealState { s ->
            val next = appendSignedTransaction(
                state = s,
                title = "Transfer $cleanRecipient",
                subtitle = note.ifBlank { "Aether Instant P2P" },
                amountIdr = -amountIdr,
                type = TxType.TRANSFER_OUT,
                category = TxCategory.TRANSFER,
                referenceId = "P2P-${UUID.randomUUID().toString().take(8).uppercase()}"
            )
            applySpareChangeRoundup(next, amountIdr)
        }
        showToast("Transfer ke $cleanRecipient terkirim")
    }

    fun createSplitBill(title: String, totalIdr: Long, rawNames: String) {
        val names = rawNames.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (title.isBlank() || totalIdr <= 0L || names.isEmpty()) {
            showToast("Lengkapi judul, total, dan daftar peserta (pisahkan koma)")
            return
        }
        val allNames = listOf("Operator (Anda)") + names
        val perPerson = totalIdr / allNames.size
        val participants = allNames.mapIndexed { idx, n ->
            SplitParticipant(name = n, shareIdr = perPerson, hasPaid = idx == 0)
        }
        val split = SplitBill(
            id = "SPL-${UUID.randomUUID().toString().take(6).uppercase()}",
            title = title.trim(),
            totalIdr = totalIdr,
            createdAtMillis = System.currentTimeMillis(),
            participants = participants
        )
        updateRealState { s -> s.copy(splitBills = listOf(split) + s.splitBills) }
        showToast("Split Bill '${split.title}' dibuat (${allNames.size} orang)")
    }

    fun markSplitParticipantPaid(splitId: String, participantIndex: Int) {
        val split = _walletState.value.splitBills.firstOrNull { it.id == splitId } ?: return
        val target = split.participants.getOrNull(participantIndex) ?: return
        if (target.hasPaid) return

        updateRealState { s ->
            val credited = appendSignedTransaction(
                state = s,
                title = "Split Masuk · ${target.name}",
                subtitle = split.title,
                amountIdr = target.shareIdr,
                type = TxType.SPLIT_SETTLE,
                category = TxCategory.TRANSFER,
                referenceId = "SPL-${split.id}-$participantIndex"
            )
            credited.copy(
                splitBills = credited.splitBills.map { b ->
                    if (b.id != splitId) b else {
                        b.copy(
                            participants = b.participants.mapIndexed { i, p ->
                                if (i == participantIndex) p.copy(hasPaid = true) else p
                            }
                        )
                    }
                }
            )
        }
        showToast("${target.name} ditandai lunas (+saldo masuk)")
    }

    fun createEscrow(title: String, counterparty: String, amountIdr: Long, releaseCode: String) {
        if (title.isBlank() || counterparty.isBlank() || amountIdr <= 0L) {
            showToast("Lengkapi detail escrow")
            return
        }
        if (releaseCode.length != 6 || !releaseCode.all { it.isDigit() }) {
            showToast("Kode rilis escrow wajib 6 digit angka")
            return
        }
        if (amountIdr > _walletState.value.mainBalanceIdr) {
            showToast("Saldo utama tidak mencukupi untuk mengunci escrow")
            return
        }
        val escrow = EscrowContract(
            id = "ESC-${UUID.randomUUID().toString().take(6).uppercase()}",
            title = title.trim(),
            counterparty = counterparty.trim(),
            amountIdr = amountIdr,
            releaseCodeHash = LedgerIntegrity.sha256Hex(releaseCode),
            releaseCodeHint = "${releaseCode.take(2)}••${releaseCode.takeLast(2)}",
            status = EscrowStatus.LOCKED,
            createdAtMillis = System.currentTimeMillis()
        )
        updateRealState { s ->
            appendSignedTransaction(
                state = s,
                title = "Escrow Lock · ${escrow.counterparty}",
                subtitle = escrow.title,
                amountIdr = -amountIdr,
                type = TxType.ESCROW_LOCK,
                category = TxCategory.ESCROW,
                referenceId = escrow.id
            ).copy(escrows = listOf(escrow) + s.escrows)
        }
        showToast("Dana dikunci di P2P Escrow (${escrow.id})")
    }

    fun releaseEscrow(escrowId: String, inputCode: String) {
        val escrow = _walletState.value.escrows.firstOrNull { it.id == escrowId } ?: return
        if (escrow.status != EscrowStatus.LOCKED) return
        val candidateHash = LedgerIntegrity.sha256Hex(inputCode.trim())
        if (candidateHash != escrow.releaseCodeHash) {
            showToast("Kode rilis SHA-256 tidak cocok! Dana tetap aman terkunci.")
            return
        }
        updateRealState { s ->
            val next = s.copy(
                escrows = s.escrows.map { e ->
                    if (e.id == escrowId) e.copy(status = EscrowStatus.RELEASED) else e
                }
            )
            appendAudit(next, "Escrow Released", "${escrow.title} dirilis ke ${escrow.counterparty}.", AuditSeverity.INFO)
        }
        showToast("Escrow berhasil dirilis ke ${escrow.counterparty}")
    }

    fun refundEscrow(escrowId: String) {
        val escrow = _walletState.value.escrows.firstOrNull { it.id == escrowId } ?: return
        if (escrow.status != EscrowStatus.LOCKED) return
        updateRealState { s ->
            appendSignedTransaction(
                state = s,
                title = "Escrow Refund · ${escrow.title}",
                subtitle = "Pembatalan kontrak ${escrow.counterparty}",
                amountIdr = escrow.amountIdr,
                type = TxType.ESCROW_RELEASE,
                category = TxCategory.ESCROW,
                referenceId = "${escrow.id}-REFUND"
            ).copy(
                escrows = s.escrows.map { e ->
                    if (e.id == escrowId) e.copy(status = EscrowStatus.REFUNDED) else e
                }
            )
        }
        showToast("Dana Escrow dikembalikan ke Saldo Utama")
    }

    // -------------------------------------------------------------------------
    // Internal Cryptographic Ledger & Persistence Helpers
    // -------------------------------------------------------------------------

    private fun appendSignedTransaction(
        state: WalletState,
        title: String,
        subtitle: String,
        amountIdr: Long,
        type: TxType,
        category: TxCategory,
        referenceId: String,
        recurringCandidate: Boolean = false
    ): WalletState {
        val newBalance = (state.mainBalanceIdr + amountIdr).coerceAtLeast(0L)
        val prevHash = state.transactions.firstOrNull()?.entryHash ?: LedgerIntegrity.GENESIS_HASH
        val signed = LedgerIntegrity.signTransaction(
            TransactionRecord(
                id = "TX-${UUID.randomUUID().toString().take(8).uppercase()}",
                title = title,
                subtitle = subtitle,
                amountIdr = amountIdr,
                balanceAfterIdr = newBalance,
                timestampMillis = System.currentTimeMillis(),
                type = type,
                category = category,
                referenceId = referenceId,
                isRecurringCandidate = recurringCandidate,
                prevHash = prevHash,
                entryHash = ""
            )
        )
        return state.copy(
            mainBalanceIdr = newBalance,
            transactions = listOf(signed) + state.transactions
        )
    }

    private fun appendAudit(
        state: WalletState,
        event: String,
        detail: String,
        severity: AuditSeverity
    ): WalletState {
        val entry = SecurityAuditEntry(
            id = "AUD-${UUID.randomUUID().toString().take(6).uppercase()}",
            event = event,
            detail = detail,
            severity = severity,
            timestampMillis = System.currentTimeMillis()
        )
        return state.copy(auditLogs = (listOf(entry) + state.auditLogs).take(60))
    }

    private fun updateRealState(transform: (WalletState) -> WalletState) {
        val updated = transform(_walletState.value)
        _walletState.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            persistIfRealSession(updated)
            runSecurityScanInternal(updated.transactions)
        }
    }

    private fun persistIfRealSession(state: WalletState) {
        // Never overwrite real encrypted vault while inside a Duress Decoy session!
        if (!_authState.value.isDuressSession) {
            repository.saveState(state)
        }
    }
}
