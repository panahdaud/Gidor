package kittoku.osc.billing

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val PRO_MAX_DEVICES = 10

@Immutable
enum class SubscriptionPlan(
    val id: String,
    val title: String,
    val durationLabel: String,
    val durationDays: Int,
    val priceEur: Double,
    val priceDisplay: String,
    val regularPriceDisplay: String,
    val monthlyEquivalent: String,
    val discountLabel: String,
    val highlightBadge: String? = null,
    val tagline: String,
    val deviceLimit: Int = PRO_MAX_DEVICES,
) {
    PRO_3M(
        id = "pro_3m",
        title = "3 Months",
        durationLabel = "90 days · Unlimited traffic",
        durationDays = 90,
        priceEur = 0.99,
        priceDisplay = "€0.99",
        regularPriceDisplay = "€2.97",
        monthlyEquivalent = "€0.33 / mo",
        discountLabel = "67% OFF",
        highlightBadge = null,
        tagline = "Low-commitment starter",
    ),
    PRO_6M(
        id = "pro_6m",
        title = "6 Months",
        durationLabel = "180 days · Unlimited traffic",
        durationDays = 180,
        priceEur = 1.99,
        priceDisplay = "€1.99",
        regularPriceDisplay = "€5.94",
        monthlyEquivalent = "€0.33 / mo",
        discountLabel = "67% OFF",
        highlightBadge = "POPULAR",
        tagline = "Half-year locked savings",
    ),
    PRO_12M(
        id = "pro_12m",
        title = "12 Months",
        durationLabel = "365 days · Unlimited traffic",
        durationDays = 365,
        priceEur = 3.99,
        priceDisplay = "€3.99",
        regularPriceDisplay = "€11.88",
        monthlyEquivalent = "€0.33 / mo",
        discountLabel = "66% OFF",
        highlightBadge = "BEST VALUE",
        tagline = "+5 bonus days · €0.01/day",
    ),
    ;

    companion object {
        fun fromId(raw: String?): SubscriptionPlan? =
            entries.firstOrNull { it.id == raw }
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val planId: String = "free",
    val subscriptionStatus: String = "inactive",
    val deviceLimit: Long = 0L,
    val subscriptionExpiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val activePlan: Boolean
        get() = subscriptionStatus == "active" && (planId == "pro_3m" || planId == "pro_6m" || planId == "pro_12m")
}

@Immutable
data class LicenseDevice(
    val deviceId: String = "",
    val deviceName: String = "Android Device",
    val model: String = "",
    val androidVersion: String = "",
    val lastActiveAtIso: String? = null,
)

@Immutable
data class LicenseSnapshot(
    val active: Boolean = false,
    val planId: String = "free",
    val status: String = "inactive",
    val keyHint: String = "",
    val deviceLimit: Int = 0,
    val expiresAtIso: String? = null,
    val claimedByUid: String? = null,
    val devices: List<LicenseDevice> = emptyList(),
)

@Immutable
data class AvailableCryptoInfo(
    val code: String,
    val name: String,
    val network: String = "",
    val minEur: Double? = null,
    val minCrypto: Double? = null,
    val eligiblePlans: List<String> = emptyList(),
) {
    val tickerUpper: String get() = code.uppercase()

    val networkBadge: String
        get() = when {
            network.isNotBlank() && !network.equals(code, ignoreCase = true) -> network.uppercase()
            code.endsWith("trc20", ignoreCase = true) -> "TRC20"
            code.endsWith("erc20", ignoreCase = true) -> "ERC20"
            code.endsWith("bsc", ignoreCase = true) -> "BSC"
            code.endsWith("sol", ignoreCase = true) -> "SOL"
            code.endsWith("matic", ignoreCase = true) -> "POLYGON"
            else -> ""
        }

    fun isEligibleFor(plan: SubscriptionPlan): Boolean = when {
        eligiblePlans.isNotEmpty() -> plan.id in eligiblePlans
        minEur != null -> plan.priceEur + 0.01 >= minEur
        else -> true
    }
}

@Immutable
data class AvailableCryptosCatalog(
    val coins: List<AvailableCryptoInfo> = emptyList(),
    val checkedAtIso: String? = null,
)

@Immutable
data class CryptoCurrencyInfo(
    val code: String,
    val name: String,
    val network: String = "",
    val logoUrl: String = "",
    val enable: Boolean = true,
) {
    val tickerUpper: String get() = code.uppercase()
    val networkBadge: String
        get() = when {
            network.isNotBlank() && !network.equals(code, ignoreCase = true) -> network.uppercase()
            code.endsWith("trc20", ignoreCase = true) -> "TRC20"
            code.endsWith("erc20", ignoreCase = true) -> "ERC20"
            code.endsWith("bsc", ignoreCase = true) -> "BSC"
            code.endsWith("sol", ignoreCase = true) -> "SOL"
            code.endsWith("matic", ignoreCase = true) -> "POLYGON"
            else -> ""
        }
}

@Immutable
data class CryptoQuote(
    val plan: SubscriptionPlan,
    val currencyCode: String,
    val estimatedAmount: Double?,
    val minAmountCrypto: Double?,
    val minAmountEur: Double?,
    val eligibleForPlan: Boolean,
)

@Immutable
data class PaymentCheckoutResult(
    val orderId: String,
    val plan: SubscriptionPlan,
    val payCurrency: String,
    val checkoutToken: String? = null,
    val paymentId: String? = null,
    val invoiceUrl: String? = null,
    val payAddress: String? = null,
    val payAmount: Double? = null,
    val payinExtraId: String? = null,
    val paymentStatus: String = "waiting",
    val network: String? = null,
    val isRenewal: Boolean = false,
)

@Immutable
enum class GatewayConfigMode {
    BACKEND_PRODUCTION,
    NOT_CONFIGURED,
}

@Immutable
sealed interface BillingUiState<out T> {
    data object Loading : BillingUiState<Nothing>
    data class Success<T>(val data: T) : BillingUiState<T>
    data class Error(val message: String) : BillingUiState<Nothing>
}
