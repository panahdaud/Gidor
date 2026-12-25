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
    val priceUsd: Double,
    val priceDisplay: String,
    val monthlyEquivalent: String,
    val badge: String? = null,
    val savingsLabel: String? = null,
    val deviceLimit: Int = PRO_MAX_DEVICES,
) {
    PRO_3M(
        id = "pro_3m",
        title = "3 Months",
        durationLabel = "90 days access",
        durationDays = 90,
        priceUsd = 0.99,
        priceDisplay = "$0.99",
        monthlyEquivalent = "$0.33 / mo",
        badge = null,
        savingsLabel = "Flexible starter",
    ),
    PRO_12M(
        id = "pro_12m",
        title = "12 Months",
        durationLabel = "365 days access",
        durationDays = 365,
        priceUsd = 2.99,
        priceDisplay = "$2.99",
        monthlyEquivalent = "$0.25 / mo",
        badge = "BEST VALUE",
        savingsLabel = "Save 25%",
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
        get() = subscriptionStatus == "active" && (planId == "pro_3m" || planId == "pro_12m")
}

@Keep
@IgnoreExtraProperties
data class UserDevice(
    val userId: String = "",
    val deviceName: String = "",
    val model: String = "",
    val androidVersion: String = "",
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentOrder(
    val userId: String = "",
    val orderId: String = "",
    val planId: String = "pro_12m",
    val priceAmount: Double = 2.99,
    val priceCurrency: String = "usd",
    val payCurrency: String = "",
    val payAmount: Double? = null,
    val paymentId: String? = null,
    val invoiceUrl: String? = null,
    val payAddress: String? = null,
    val paymentStatus: String = "waiting",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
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
    val minAmountUsd: Double?,
    val eligibleForPlan: Boolean,
)

@Immutable
data class PaymentCheckoutResult(
    val orderId: String,
    val plan: SubscriptionPlan,
    val payCurrency: String,
    val paymentId: String? = null,
    val invoiceUrl: String? = null,
    val payAddress: String? = null,
    val payAmount: Double? = null,
    val payinExtraId: String? = null,
    val paymentStatus: String = "waiting",
    val network: String? = null,
)

@Immutable
enum class GatewayConfigMode {
    BACKEND_PRODUCTION,
    DIRECT_PROTOTYPE,
    NOT_CONFIGURED,
}

@Immutable
sealed interface BillingUiState<out T> {
    data object Loading : BillingUiState<Nothing>
    data class Success<T>(val data: T) : BillingUiState<T>
    data class Error(val message: String) : BillingUiState<Nothing>
}
