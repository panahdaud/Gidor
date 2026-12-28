package kittoku.osc.billing

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProUiState(
    val selectedPlan: SubscriptionPlan = SubscriptionPlan.PRO_12M,
    val availableCatalog: AvailableCryptosCatalog = AvailableCryptosCatalog(),
    val isLoadingCatalog: Boolean = false,
    val allCurrencies: List<CryptoCurrencyInfo> = emptyList(),
    val isLoadingCurrencies: Boolean = false,
    val currenciesError: String? = null,
    val selectedCurrencyCode: String? = null,
    val selectedCurrencyName: String? = null,
    val quote: CryptoQuote? = null,
    val isLoadingQuote: Boolean = false,

    val licenseKey: String? = null,
    val snapshot: LicenseSnapshot = LicenseSnapshot(),
    val isCheckingLicense: Boolean = false,
    val licenseMessage: String? = null,
    val licenseError: String? = null,

    val isCreatingCheckout: Boolean = false,
    val activeCheckout: PaymentCheckoutResult? = null,
    val livePaymentStatus: String? = null,
    val checkoutError: String? = null,
    val newlyIssuedKey: String? = null,
    val isRenewalMode: Boolean = false,
    val gatewayMode: GatewayConfigMode = NowPaymentsService.configMode,
) {
    fun eligibleCoinsFor(plan: SubscriptionPlan): List<AvailableCryptoInfo> =
        availableCatalog.coins.filter { it.isEligibleFor(plan) }

    val selectedCoinMinEur: Double?
        get() {
            val code = selectedCurrencyCode ?: return null
            return availableCatalog.coins.firstOrNull { it.code.equals(code, ignoreCase = true) }?.minEur
                ?: quote?.minAmountEur
        }
}

class LicenseViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(ProUiState())
    val state: StateFlow<ProUiState> = _state.asStateFlow()

    private var quoteJob: Job? = null
    private var pollJob: Job? = null

    init {
        val savedKey = LicenseStore.loadLicenseKey(appContext)
        val pending = LicenseStore.loadPendingCheckout(appContext)
        _state.update { s ->
            s.copy(
                licenseKey = savedKey,
                activeCheckout = pending?.let {
                    PaymentCheckoutResult(
                        orderId = it.orderId,
                        plan = SubscriptionPlan.fromId(it.planId) ?: SubscriptionPlan.PRO_12M,
                        payCurrency = it.payCurrency,
                        checkoutToken = it.checkoutToken,
                        paymentId = it.paymentId,
                        invoiceUrl = it.invoiceUrl,
                        payAddress = it.payAddress,
                        payAmount = it.payAmount,
                        paymentStatus = "waiting",
                        isRenewal = it.isRenewal,
                    )
                },
                livePaymentStatus = pending?.let { "waiting" },
            )
        }

        if (NowPaymentsService.configMode == GatewayConfigMode.BACKEND_PRODUCTION) {
            loadCryptoData()
            if (savedKey != null) refreshLicenseStatus(savedKey)
            if (pending != null) {
                pollOrderUntilFulfilled(pending.orderId, pending.checkoutToken, pending.paymentId, null)
            }
        }
    }

    fun selectPlan(plan: SubscriptionPlan) {
        val current = _state.value
        val eligible = current.eligibleCoinsFor(plan)
        val keepCurrent = current.selectedCurrencyCode?.let { code ->
            eligible.any { it.code.equals(code, ignoreCase = true) }
        } ?: false
        val nextCoin = if (keepCurrent) current.selectedCurrencyCode else eligible.firstOrNull()?.code ?: current.selectedCurrencyCode
        val nextName = if (keepCurrent) current.selectedCurrencyName else eligible.firstOrNull()?.name ?: current.selectedCurrencyName
        _state.update {
            it.copy(
                selectedPlan = plan,
                selectedCurrencyCode = nextCoin,
                selectedCurrencyName = nextName,
                checkoutError = null,
            )
        }
        if (nextCoin != null) refreshQuote(plan, nextCoin)
    }

    fun selectCoin(code: String, name: String) {
        val normalized = code.trim().lowercase()
        _state.update {
            it.copy(
                selectedCurrencyCode = normalized,
                selectedCurrencyName = name,
                checkoutError = null,
            )
        }
        refreshQuote(_state.value.selectedPlan, normalized)
    }

    fun setRenewalMode(enabled: Boolean) {
        _state.update { it.copy(isRenewalMode = enabled && it.licenseKey != null && it.snapshot.active) }
    }

    fun loadCryptoData() {
        if (NowPaymentsService.configMode != GatewayConfigMode.BACKEND_PRODUCTION) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingCatalog = true, isLoadingCurrencies = true, currenciesError = null) }
            val catalogResult = NowPaymentsService.fetchAvailableCryptos()
            catalogResult.onSuccess { cat ->
                val plan = _state.value.selectedPlan
                val preferred = cat.coins.firstOrNull { it.isEligibleFor(plan) } ?: cat.coins.firstOrNull()
                _state.update { s ->
                    s.copy(
                        availableCatalog = cat,
                        isLoadingCatalog = false,
                        selectedCurrencyCode = s.selectedCurrencyCode ?: preferred?.code,
                        selectedCurrencyName = s.selectedCurrencyName ?: preferred?.name,
                    )
                }
                (_state.value.selectedCurrencyCode ?: preferred?.code)?.let {
                    refreshQuote(plan, it)
                }
            }.onFailure {
                _state.update { s -> s.copy(isLoadingCatalog = false) }
            }

            NowPaymentsService.fetchCurrencies().onSuccess { list ->
                _state.update { s ->
                    val defaultCode = s.selectedCurrencyCode
                        ?: list.firstOrNull { it.code == "ltc" }?.code
                        ?: list.firstOrNull { it.code == "usdttrc20" }?.code
                        ?: list.firstOrNull()?.code
                    val defaultName = s.selectedCurrencyName
                        ?: list.firstOrNull { it.code == defaultCode }?.name
                    s.copy(
                        allCurrencies = list,
                        isLoadingCurrencies = false,
                        selectedCurrencyCode = defaultCode,
                        selectedCurrencyName = defaultName,
                    )
                }
            }.onFailure { err ->
                _state.update { s ->
                    s.copy(
                        isLoadingCurrencies = false,
                        currenciesError = err.message ?: "Unable to load cryptocurrencies",
                    )
                }
            }
        }
    }

    private fun refreshQuote(plan: SubscriptionPlan, currencyCode: String) {
        quoteJob?.cancel()
        quoteJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingQuote = true, quote = null) }
            NowPaymentsService.fetchQuote(plan, currencyCode).onSuccess { q ->
                _state.update { it.copy(quote = q, isLoadingQuote = false) }
            }.onFailure {
                _state.update { it.copy(isLoadingQuote = false) }
            }
        }
    }

    fun startDirectPayment(idToken: String? = null) {
        val current = _state.value
        val coin = current.selectedCurrencyCode
        if (coin.isNullOrBlank()) {
            _state.update { it.copy(checkoutError = "Choose an available cryptocurrency first.") }
            return
        }
        val renewKey = if (current.isRenewalMode) current.licenseKey else null
        val checkoutToken = LicenseStore.generateCheckoutToken()
        viewModelScope.launch {
            _state.update { it.copy(isCreatingCheckout = true, checkoutError = null, newlyIssuedKey = null) }
            NowPaymentsService.createDirectPayment(
                plan = current.selectedPlan,
                payCurrency = coin,
                checkoutToken = checkoutToken,
                renewLicenseKey = renewKey,
                idToken = idToken,
            ).onSuccess { checkout ->
                val token = checkout.checkoutToken ?: checkoutToken
                LicenseStore.savePendingCheckout(
                    appContext,
                    PendingCheckoutStoreRecord(
                        orderId = checkout.orderId,
                        checkoutToken = token,
                        planId = checkout.plan.id,
                        payCurrency = checkout.payCurrency,
                        paymentId = checkout.paymentId,
                        payAddress = checkout.payAddress,
                        payAmount = checkout.payAmount,
                        isRenewal = checkout.isRenewal,
                    )
                )
                _state.update {
                    it.copy(
                        isCreatingCheckout = false,
                        activeCheckout = checkout,
                        livePaymentStatus = checkout.paymentStatus,
                    )
                }
                pollOrderUntilFulfilled(checkout.orderId, token, checkout.paymentId, idToken)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isCreatingCheckout = false,
                        checkoutError = err.message ?: "Unable to create crypto payment",
                    )
                }
            }
        }
    }

    fun startInvoiceCheckout(idToken: String? = null, onOpenUrl: (String) -> Unit) {
        val current = _state.value
        val renewKey = if (current.isRenewalMode) current.licenseKey else null
        val checkoutToken = LicenseStore.generateCheckoutToken()
        viewModelScope.launch {
            _state.update { it.copy(isCreatingCheckout = true, checkoutError = null, newlyIssuedKey = null) }
            NowPaymentsService.createInvoice(
                plan = current.selectedPlan,
                payCurrency = current.selectedCurrencyCode,
                checkoutToken = checkoutToken,
                renewLicenseKey = renewKey,
                idToken = idToken,
            ).onSuccess { checkout ->
                val token = checkout.checkoutToken ?: checkoutToken
                LicenseStore.savePendingCheckout(
                    appContext,
                    PendingCheckoutStoreRecord(
                        orderId = checkout.orderId,
                        checkoutToken = token,
                        planId = checkout.plan.id,
                        payCurrency = checkout.payCurrency,
                        paymentId = checkout.paymentId,
                        invoiceUrl = checkout.invoiceUrl,
                        isRenewal = checkout.isRenewal,
                    )
                )
                _state.update {
                    it.copy(
                        isCreatingCheckout = false,
                        activeCheckout = checkout,
                        livePaymentStatus = checkout.paymentStatus,
                    )
                }
                pollOrderUntilFulfilled(checkout.orderId, token, checkout.paymentId, idToken)
                checkout.invoiceUrl?.let(onOpenUrl)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isCreatingCheckout = false,
                        checkoutError = err.message ?: "Unable to create hosted invoice",
                    )
                }
            }
        }
    }

    fun checkOrderNow(idToken: String? = null) {
        val checkout = _state.value.activeCheckout ?: return
        viewModelScope.launch {
            checkOrderOnce(checkout.orderId, checkout.checkoutToken, checkout.paymentId, idToken)
        }
    }

    private suspend fun checkOrderOnce(
        orderId: String,
        checkoutToken: String?,
        paymentId: String?,
        idToken: String?,
    ): Boolean {
        if (!paymentId.isNullOrBlank()) {
            NowPaymentsService.pollPaymentStatus(paymentId, checkoutToken, idToken).onSuccess { status ->
                _state.update { it.copy(livePaymentStatus = status) }
            }
        }
        val orderRes = NowPaymentsService.retrieveOrderKey(orderId, checkoutToken, idToken).getOrNull()
            ?: return false
        _state.update { it.copy(livePaymentStatus = orderRes.paymentStatus) }

        if (orderRes.fulfilled) {
            LicenseStore.clearPendingCheckout(appContext)
            val issuedKey = orderRes.licenseKey
            if (!issuedKey.isNullOrBlank() && LicenseStore.isValidFormat(issuedKey)) {
                LicenseStore.saveLicenseKey(appContext, issuedKey)
                _state.update {
                    it.copy(
                        licenseKey = issuedKey,
                        newlyIssuedKey = issuedKey,
                        licenseMessage = "Your new Gidor Pro license key is active and saved on this device!",
                    )
                }
                activateLicenseKey(issuedKey) {}
            } else {
                // Renewal completed
                _state.value.licenseKey?.let { refreshLicenseStatus(it) }
                _state.update {
                    it.copy(
                        licenseMessage = "Your license key has been extended! Thank you for renewing Gidor Pro.",
                        isRenewalMode = false,
                    )
                }
            }
            return true
        }
        return orderRes.paymentStatus in setOf("failed", "refunded", "expired")
    }

    private fun pollOrderUntilFulfilled(
        orderId: String,
        checkoutToken: String?,
        paymentId: String?,
        idToken: String?,
    ) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            repeat(60) {
                delay(8_000L)
                val done = checkOrderOnce(orderId, checkoutToken, paymentId, idToken)
                if (done) return@launch
            }
        }
    }

    fun activateLicenseKey(rawKey: String, onComplete: (Result<LicenseSnapshot>) -> Unit) {
        val normalized = LicenseStore.normalizeKey(rawKey)
        if (!LicenseStore.isValidFormat(normalized)) {
            val err = IllegalArgumentException("Enter a valid key (GDR-XXXX-XXXX-XXXX-XXXX).")
            _state.update { it.copy(licenseError = err.message) }
            onComplete(Result.failure(err))
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isCheckingLicense = true, licenseError = null, licenseMessage = null) }
            val device = LicenseStore.currentDevicePayload(appContext)
            val res = NowPaymentsService.activateLicense(normalized, device)
            res.onSuccess { snap ->
                LicenseStore.saveLicenseKey(appContext, normalized)
                _state.update {
                    it.copy(
                        licenseKey = normalized,
                        snapshot = snap,
                        isCheckingLicense = false,
                        licenseMessage = "License verified — Pro active on up to ${snap.deviceLimit} devices!",
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isCheckingLicense = false,
                        licenseError = err.message ?: "Unable to activate license key",
                    )
                }
            }
            onComplete(res)
        }
    }

    fun refreshLicenseStatus(keyOverride: String? = null) {
        val key = keyOverride ?: _state.value.licenseKey ?: return
        viewModelScope.launch {
            _state.update { it.copy(isCheckingLicense = true, licenseError = null) }
            NowPaymentsService.fetchLicenseStatus(key).onSuccess { snap ->
                _state.update { it.copy(snapshot = snap, isCheckingLicense = false) }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isCheckingLicense = false,
                        licenseError = err.message ?: "Unable to check license status",
                    )
                }
            }
        }
    }

    fun removeDevice(deviceId: String) {
        val key = _state.value.licenseKey ?: return
        viewModelScope.launch {
            _state.update { it.copy(isCheckingLicense = true, licenseError = null) }
            NowPaymentsService.removeLicenseDevice(key, deviceId).onSuccess {
                refreshLicenseStatus(key)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isCheckingLicense = false,
                        licenseError = err.message ?: "Unable to remove device",
                    )
                }
            }
        }
    }

    fun linkCurrentKeyToGoogle(idToken: String, onDone: (Result<String>) -> Unit) {
        val key = _state.value.licenseKey
        if (key.isNullOrBlank()) {
            onDone(Result.failure(IllegalStateException("Activate or purchase a license key first.")))
            return
        }
        viewModelScope.launch {
            val res = NowPaymentsService.linkLicenseToGoogle(key, idToken)
            res.onSuccess {
                _state.update { it.copy(licenseMessage = "License key backed up to your Google account!") }
                refreshLicenseStatus(key)
            }
            onDone(res)
        }
    }

    fun signOutLicenseLocally() {
        LicenseStore.clearLicenseKey(appContext)
        _state.update {
            it.copy(
                licenseKey = null,
                snapshot = LicenseSnapshot(),
                newlyIssuedKey = null,
                isRenewalMode = false,
                licenseMessage = "License removed from this device. Use your GDR key anytime to re-activate.",
            )
        }
    }

    fun dismissCheckout() {
        pollJob?.cancel()
        LicenseStore.clearPendingCheckout(appContext)
        _state.update { it.copy(activeCheckout = null, livePaymentStatus = null, checkoutError = null) }
    }

    fun dismissIssuedKeyBanner() {
        _state.update { it.copy(newlyIssuedKey = null) }
    }

    override fun onCleared() {
        quoteJob?.cancel()
        pollJob?.cancel()
        super.onCleared()
    }
}
