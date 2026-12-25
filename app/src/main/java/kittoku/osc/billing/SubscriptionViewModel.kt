package kittoku.osc.billing

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SubscriptionCheckoutState(
    val selectedPlan: SubscriptionPlan = SubscriptionPlan.PRO_12M,
    val currencies: List<CryptoCurrencyInfo> = emptyList(),
    val isLoadingCurrencies: Boolean = false,
    val currenciesError: String? = null,
    val selectedCurrency: CryptoCurrencyInfo? = null,
    val quote: CryptoQuote? = null,
    val isLoadingQuote: Boolean = false,
    val isCreatingCheckout: Boolean = false,
    val activeCheckout: PaymentCheckoutResult? = null,
    val livePaymentStatus: String? = null,
    val checkoutError: String? = null,
    val checkoutMessage: String? = null,
    val gatewayMode: GatewayConfigMode = NowPaymentsService.configMode,
)

class SubscriptionViewModel(
    private val userId: String,
    private val repository: SubscriptionRepository,
    appContext: Context,
) : ViewModel() {

    private val _checkoutState = MutableStateFlow(SubscriptionCheckoutState())
    val checkoutState: StateFlow<SubscriptionCheckoutState> = _checkoutState.asStateFlow()

    private var quoteJob: Job? = null
    private var pollJob: Job? = null

    val accountState: StateFlow<BillingUiState<UserAccount?>> = repository.observeUserAccount()
        .map<UserAccount?, BillingUiState<UserAccount?>> { BillingUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(BillingUiState.Error((firestoreError ?: error).message ?: "Failed to load account"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BillingUiState.Loading)

    val ordersState: StateFlow<BillingUiState<List<PaymentOrder>>> = repository.observeOrders()
        .map<List<PaymentOrder>, BillingUiState<List<PaymentOrder>>> { BillingUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(BillingUiState.Error((firestoreError ?: error).message ?: "Failed to load orders"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BillingUiState.Loading)

    val devicesState: StateFlow<BillingUiState<List<UserDevice>>> = repository.observeDevices()
        .map<List<UserDevice>, BillingUiState<List<UserDevice>>> { BillingUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(BillingUiState.Error((firestoreError ?: error).message ?: "Failed to load devices"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BillingUiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureAccountInitialized()
            repository.registerCurrentDevice(appContext)
        }
        if (NowPaymentsService.configMode != GatewayConfigMode.NOT_CONFIGURED) {
            loadCurrencies()
        }
    }

    fun selectPlan(plan: SubscriptionPlan) {
        _checkoutState.update { it.copy(selectedPlan = plan, checkoutError = null) }
        _checkoutState.value.selectedCurrency?.let { refreshQuote(plan, it.code) }
    }

    fun selectCurrency(currency: CryptoCurrencyInfo) {
        _checkoutState.update { it.copy(selectedCurrency = currency, checkoutError = null) }
        refreshQuote(_checkoutState.value.selectedPlan, currency.code)
    }

    fun loadCurrencies() {
        if (NowPaymentsService.configMode == GatewayConfigMode.NOT_CONFIGURED) return
        viewModelScope.launch {
            _checkoutState.update { it.copy(isLoadingCurrencies = true, currenciesError = null) }
            val result = NowPaymentsService.fetchCurrencies()
            result.onSuccess { list ->
                val defaultCoin = _checkoutState.value.selectedCurrency
                    ?: list.firstOrNull { it.code == "usdttrc20" }
                    ?: list.firstOrNull { it.code == "ltc" }
                    ?: list.firstOrNull()
                _checkoutState.update {
                    it.copy(
                        currencies = list,
                        isLoadingCurrencies = false,
                        selectedCurrency = defaultCoin,
                    )
                }
                if (defaultCoin != null) {
                    refreshQuote(_checkoutState.value.selectedPlan, defaultCoin.code)
                }
            }.onFailure { err ->
                _checkoutState.update {
                    it.copy(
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
            _checkoutState.update { it.copy(isLoadingQuote = true, quote = null) }
            val result = NowPaymentsService.fetchQuote(plan, currencyCode)
            result.onSuccess { q ->
                _checkoutState.update { it.copy(quote = q, isLoadingQuote = false) }
            }.onFailure {
                _checkoutState.update { it.copy(isLoadingQuote = false) }
            }
        }
    }

    fun startInvoiceCheckout(onOpenUrl: (String) -> Unit) {
        val state = _checkoutState.value
        val plan = state.selectedPlan
        val coin = state.selectedCurrency?.code
        viewModelScope.launch {
            _checkoutState.update { it.copy(isCreatingCheckout = true, checkoutError = null, checkoutMessage = null) }
            val token = repository.getFirebaseIdToken()
            val result = NowPaymentsService.createInvoice(plan, coin, userId, token)
            result.onSuccess { checkout ->
                repository.recordPendingOrder(checkout)
                _checkoutState.update {
                    it.copy(
                        isCreatingCheckout = false,
                        activeCheckout = checkout,
                        livePaymentStatus = checkout.paymentStatus,
                        checkoutMessage = "Invoice ready — complete payment in your browser.",
                    )
                }
                checkout.invoiceUrl?.let(onOpenUrl)
            }.onFailure { err ->
                _checkoutState.update {
                    it.copy(
                        isCreatingCheckout = false,
                        checkoutError = err.message ?: "Unable to create invoice",
                    )
                }
            }
        }
    }

    fun startDirectPayment() {
        val state = _checkoutState.value
        val plan = state.selectedPlan
        val coin = state.selectedCurrency?.code
        if (coin.isNullOrBlank()) {
            _checkoutState.update { it.copy(checkoutError = "Select a cryptocurrency first.") }
            return
        }
        viewModelScope.launch {
            _checkoutState.update { it.copy(isCreatingCheckout = true, checkoutError = null, checkoutMessage = null) }
            val token = repository.getFirebaseIdToken()
            val result = NowPaymentsService.createDirectPayment(plan, coin, userId, token)
            result.onSuccess { checkout ->
                repository.recordPendingOrder(checkout)
                _checkoutState.update {
                    it.copy(
                        isCreatingCheckout = false,
                        activeCheckout = checkout,
                        livePaymentStatus = checkout.paymentStatus,
                        checkoutMessage = "Send the exact amount below to activate ${plan.title}.",
                    )
                }
                checkout.paymentId?.let { startPollingPayment(it) }
            }.onFailure { err ->
                _checkoutState.update {
                    it.copy(
                        isCreatingCheckout = false,
                        checkoutError = err.message ?: "Unable to create crypto payment",
                    )
                }
            }
        }
    }

    fun checkPaymentNow() {
        val paymentId = _checkoutState.value.activeCheckout?.paymentId ?: return
        viewModelScope.launch {
            val token = repository.getFirebaseIdToken()
            NowPaymentsService.pollPaymentStatus(paymentId, token).onSuccess { status ->
                _checkoutState.update { it.copy(livePaymentStatus = status) }
            }
        }
    }

    private fun startPollingPayment(paymentId: String) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            val terminal = setOf("finished", "failed", "refunded", "expired")
            while (true) {
                delay(10_000L)
                val token = repository.getFirebaseIdToken()
                val res = NowPaymentsService.pollPaymentStatus(paymentId, token)
                val status = res.getOrNull() ?: continue
                _checkoutState.update { it.copy(livePaymentStatus = status) }
                if (status in terminal) break
            }
        }
    }

    fun dismissCheckout() {
        pollJob?.cancel()
        _checkoutState.update { it.copy(activeCheckout = null, livePaymentStatus = null, checkoutMessage = null) }
    }

    fun clearError() {
        _checkoutState.update { it.copy(checkoutError = null) }
    }

    fun removeDevice(deviceId: String) {
        viewModelScope.launch {
            repository.removeDevice(deviceId)
        }
    }

    override fun onCleared() {
        quoteJob?.cancel()
        pollJob?.cancel()
        super.onCleared()
    }
}
