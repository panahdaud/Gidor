package kittoku.osc.billing

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom

data class PendingCheckoutStoreRecord(
    val orderId: String,
    val checkoutToken: String,
    val planId: String,
    val payCurrency: String,
    val paymentId: String? = null,
    val invoiceUrl: String? = null,
    val payAddress: String? = null,
    val payAmount: Double? = null,
    val isRenewal: Boolean = false,
)

data class LicenseDevicePayload(
    val deviceId: String,
    val deviceName: String,
    val model: String,
    val androidVersion: String,
)

object LicenseStore {
    private const val PREFS_NAME = "gidor_license_v2"
    private const val KEY_LICENSE = "active_license_key"
    private const val KEY_PENDING_ORDER_ID = "pending_order_id"
    private const val KEY_PENDING_CHECKOUT_TOKEN = "pending_checkout_token"
    private const val KEY_PENDING_PLAN_ID = "pending_plan_id"
    private const val KEY_PENDING_CURRENCY = "pending_currency"
    private const val KEY_PENDING_PAYMENT_ID = "pending_payment_id"
    private const val KEY_PENDING_INVOICE_URL = "pending_invoice_url"
    private const val KEY_PENDING_PAY_ADDRESS = "pending_pay_address"
    private const val KEY_PENDING_PAY_AMOUNT = "pending_pay_amount"
    private const val KEY_PENDING_IS_RENEWAL = "pending_is_renewal"

    private val LICENSE_REGEX = Regex("^GDR-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$")
    private val TOKEN_REGEX = Regex("^[a-zA-Z0-9_-]{32,128}$")

    fun normalizeKey(raw: String): String =
        raw.trim().uppercase().replace(Regex("\\s+"), "")

    fun isValidFormat(raw: String): Boolean =
        LICENSE_REGEX.matches(normalizeKey(raw))

    fun formatAsTyping(raw: String): String {
        val stripped = raw.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
        val withoutPrefix = if (stripped.startsWith("GDR")) stripped.drop(3) else stripped
        val clean = withoutPrefix.take(16)
        if (clean.isEmpty()) return if (stripped.isEmpty()) "" else "GDR-"
        val chunks = clean.chunked(4).joinToString("-")
        return "GDR-$chunks"
    }

    fun maskKey(key: String): String {
        val normalized = normalizeKey(key)
        return if (normalized.length >= 8) {
            "GDR-••••-••••-••••-${normalized.takeLast(4)}"
        } else {
            "GDR-••••-••••-••••-••••"
        }
    }

    fun generateCheckoutToken(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadLicenseKey(context: Context): String? {
        val stored = prefs(context).getString(KEY_LICENSE, null)?.let(::normalizeKey)
        return stored?.takeIf(::isValidFormat)
    }

    fun saveLicenseKey(context: Context, rawKey: String): Result<String> {
        val normalized = normalizeKey(rawKey)
        if (!isValidFormat(normalized)) {
            return Result.failure(
                IllegalArgumentException("Enter a valid key in the format GDR-XXXX-XXXX-XXXX-XXXX.")
            )
        }
        prefs(context).edit { putString(KEY_LICENSE, normalized) }
        return Result.success(normalized)
    }

    fun clearLicenseKey(context: Context) {
        prefs(context).edit { remove(KEY_LICENSE) }
    }

    fun savePendingCheckout(context: Context, record: PendingCheckoutStoreRecord) {
        prefs(context).edit {
            putString(KEY_PENDING_ORDER_ID, record.orderId)
            putString(KEY_PENDING_CHECKOUT_TOKEN, record.checkoutToken)
            putString(KEY_PENDING_PLAN_ID, record.planId)
            putString(KEY_PENDING_CURRENCY, record.payCurrency)
            putString(KEY_PENDING_PAYMENT_ID, record.paymentId)
            putString(KEY_PENDING_INVOICE_URL, record.invoiceUrl)
            putString(KEY_PENDING_PAY_ADDRESS, record.payAddress)
            if (record.payAmount != null) {
                putString(KEY_PENDING_PAY_AMOUNT, record.payAmount.toString())
            } else {
                remove(KEY_PENDING_PAY_AMOUNT)
            }
            putBoolean(KEY_PENDING_IS_RENEWAL, record.isRenewal)
        }
    }

    fun loadPendingCheckout(context: Context): PendingCheckoutStoreRecord? {
        val p = prefs(context)
        val orderId = p.getString(KEY_PENDING_ORDER_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val token = p.getString(KEY_PENDING_CHECKOUT_TOKEN, null)?.takeIf { TOKEN_REGEX.matches(it) } ?: return null
        val planId = p.getString(KEY_PENDING_PLAN_ID, null) ?: return null
        val payCurrency = p.getString(KEY_PENDING_CURRENCY, null) ?: "any"
        return PendingCheckoutStoreRecord(
            orderId = orderId,
            checkoutToken = token,
            planId = planId,
            payCurrency = payCurrency,
            paymentId = p.getString(KEY_PENDING_PAYMENT_ID, null),
            invoiceUrl = p.getString(KEY_PENDING_INVOICE_URL, null),
            payAddress = p.getString(KEY_PENDING_PAY_ADDRESS, null),
            payAmount = p.getString(KEY_PENDING_PAY_AMOUNT, null)?.toDoubleOrNull(),
            isRenewal = p.getBoolean(KEY_PENDING_IS_RENEWAL, false),
        )
    }

    fun clearPendingCheckout(context: Context) {
        prefs(context).edit {
            remove(KEY_PENDING_ORDER_ID)
            remove(KEY_PENDING_CHECKOUT_TOKEN)
            remove(KEY_PENDING_PLAN_ID)
            remove(KEY_PENDING_CURRENCY)
            remove(KEY_PENDING_PAYMENT_ID)
            remove(KEY_PENDING_INVOICE_URL)
            remove(KEY_PENDING_PAY_ADDRESS)
            remove(KEY_PENDING_PAY_AMOUNT)
            remove(KEY_PENDING_IS_RENEWAL)
        }
    }

    @SuppressLint("HardwareIds")
    fun currentDevicePayload(context: Context): LicenseDevicePayload {
        val appCtx = context.applicationContext
        val rawId = Settings.Secure.getString(appCtx.contentResolver, Settings.Secure.ANDROID_ID) ?: Build.MODEL
        val hashedId = "dev_" + MessageDigest.getInstance("SHA-256")
            .digest(rawId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(20)
        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val deviceName = "$manufacturer ${Build.MODEL}".trim().ifBlank { "Android Device" }.take(100)
        return LicenseDevicePayload(
            deviceId = hashedId,
            deviceName = deviceName,
            model = Build.MODEL.orEmpty().ifBlank { "Android" }.take(120),
            androidVersion = (Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString()).take(32),
        )
    }
}
