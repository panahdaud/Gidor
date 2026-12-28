package kittoku.osc.billing

import kittoku.osc.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class RetrievedOrderResult(
    val orderId: String,
    val planId: String,
    val paymentStatus: String,
    val fulfilled: Boolean,
    val keyHint: String?,
    val licenseKey: String?,
)

object NowPaymentsService {
    private const val DEFAULT_BILLING_BASE_URL = "https://billing.gidor.co"

    private val POPULAR_ORDER = listOf(
        "ltc", "trx", "xlm", "doge", "xrp", "algo", "nano", "sol",
        "usdttrc20", "usdtbsc", "usdtsol", "usdcsol", "usdtmatic",
        "usdcbsc", "ton", "dash", "bch", "ada", "xmr", "bnbbsc", "btc", "eth", "usdterc20",
    )

    private fun cleanUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (
            trimmed.isEmpty() ||
            trimmed.equals("null", ignoreCase = true) ||
            trimmed.endsWith("_PLACEHOLDER") ||
            trimmed.endsWith("_DEFAULT_VALUE")
        ) {
            ""
        } else {
            trimmed
        }
    }

    private val billingBaseUrl: String
        get() = cleanUrl(BuildConfig.GIDOR_BILLING_BASE_URL).ifBlank { DEFAULT_BILLING_BASE_URL }.trimEnd('/')

    // Strictly HTTPS in production — no plaintext HTTP billing calls allowed
    val configMode: GatewayConfigMode
        get() = if (billingBaseUrl.startsWith("https://")) {
            GatewayConfigMode.BACKEND_PRODUCTION
        } else {
            GatewayConfigMode.NOT_CONFIGURED
        }

    private fun backendBase(): String = billingBaseUrl

    private fun openRequest(
        urlStr: String,
        method: String = "GET",
        bearerToken: String? = null,
        checkoutToken: String? = null,
        licenseKey: String? = null,
        jsonBody: JSONObject? = null,
        readTimeoutMs: Int = 15_000,
    ): JSONObject {
        require(urlStr.startsWith("https://")) { "Billing requests require HTTPS." }
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer ${bearerToken.trim()}")
            }
            if (!checkoutToken.isNullOrBlank()) {
                setRequestProperty("X-Checkout-Token", checkoutToken.trim())
            }
            if (!licenseKey.isNullOrBlank()) {
                setRequestProperty("X-License-Key", LicenseStore.normalizeKey(licenseKey))
            }
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(jsonBody.toString())
                }
            }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching {
                    val obj = JSONObject(text)
                    obj.optString("error").ifBlank { obj.optString("message") }
                }.getOrDefault("").ifBlank { "HTTP $code" }
                throw IllegalStateException(msg)
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: java.io.IOException) {
            throw IllegalStateException(
                "Billing server ($billingBaseUrl) is temporarily unreachable. Check your internet connection and try again."
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchAvailableCryptos(): Result<AvailableCryptosCatalog> = withContext(Dispatchers.IO) {
        runCatching {
            if (configMode != GatewayConfigMode.BACKEND_PRODUCTION) {
                throw IllegalStateException("Billing backend is not configured.")
            }
            val json = openRequest("${backendBase()}/v1/available-cryptos", readTimeoutMs = 15_000)
            val arr = json.optJSONArray("coins")
            val coins = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val code = obj.optString("code").trim().lowercase()
                        if (code.isBlank()) continue
                        val plansArr = obj.optJSONArray("eligiblePlans")
                        val eligible = buildList {
                            if (plansArr != null) {
                                for (j in 0 until plansArr.length()) {
                                    plansArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                                }
                            }
                        }
                        add(
                            AvailableCryptoInfo(
                                code = code,
                                name = obj.optString("name").ifBlank { code.uppercase() },
                                network = obj.optString("network"),
                                minEur = obj.optDouble("minEur").takeIf { !it.isNaN() },
                                minCrypto = obj.optDouble("minCrypto").takeIf { !it.isNaN() },
                                eligiblePlans = eligible,
                            )
                        )
                    }
                }
            }.sortedWith(compareBy<AvailableCryptoInfo> { it.minEur ?: Double.MAX_VALUE }.thenBy { it.code })
            AvailableCryptosCatalog(
                coins = coins,
                checkedAtIso = json.optString("checkedAt").takeIf { it.isNotBlank() },
            )
        }
    }

    suspend fun fetchCurrencies(): Result<List<CryptoCurrencyInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            if (configMode != GatewayConfigMode.BACKEND_PRODUCTION) {
                throw IllegalStateException("Configure GIDOR_BILLING_BASE_URL to load supported cryptocurrencies.")
            }
            val json = openRequest("${backendBase()}/v1/currencies")
            parseFullCurrencies(json)
        }
    }

    private fun parseFullCurrencies(json: JSONObject): List<CryptoCurrencyInfo> {
        val arr = json.optJSONArray("currencies") ?: return emptyList()
        val list = mutableListOf<CryptoCurrencyInfo>()
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            when (item) {
                is JSONObject -> {
                    val enabled = item.optBoolean("enable", true)
                    val code = item.optString("code").trim().lowercase()
                    if (!enabled || code.isBlank()) continue
                    list.add(
                        CryptoCurrencyInfo(
                            code = code,
                            name = item.optString("name").ifBlank { code.uppercase() },
                            network = item.optString("network"),
                            logoUrl = item.optString("logo_url"),
                            enable = enabled,
                        )
                    )
                }
                is String -> {
                    val code = item.trim().lowercase()
                    if (code.isNotBlank()) {
                        list.add(CryptoCurrencyInfo(code = code, name = code.uppercase()))
                    }
                }
            }
        }
        return list.distinctBy { it.code }.sortedWith(
            compareBy<CryptoCurrencyInfo> { info ->
                val idx = POPULAR_ORDER.indexOf(info.code)
                if (idx >= 0) idx else Int.MAX_VALUE
            }.thenBy { it.code }
        )
    }

    suspend fun fetchQuote(plan: SubscriptionPlan, currencyCode: String): Result<CryptoQuote> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeCode = currencyCode.trim().lowercase()
                val encoded = URLEncoder.encode(safeCode, "UTF-8")
                if (configMode != GatewayConfigMode.BACKEND_PRODUCTION) {
                    throw IllegalStateException("Payment gateway not configured")
                }
                val json = openRequest(
                    "${backendBase()}/v1/quote?plan_id=${plan.id}&currency=$encoded",
                    readTimeoutMs = 10_000,
                )
                val estObj = json.optJSONObject("estimate")
                val minObj = json.optJSONObject("minAmount")
                val estimated = estObj?.optDouble("estimated_amount")?.takeIf { !it.isNaN() }
                val minCrypto = minObj?.optDouble("min_amount")?.takeIf { !it.isNaN() }
                val minEur = minObj?.optDouble("fiat_equivalent")?.takeIf { !it.isNaN() }
                val eligible = minEur == null || plan.priceEur + 0.01 >= minEur
                CryptoQuote(plan, safeCode, estimated, minCrypto, minEur, eligible)
            }
        }

    suspend fun createInvoice(
        plan: SubscriptionPlan,
        payCurrency: String?,
        checkoutToken: String,
        renewLicenseKey: String? = null,
        idToken: String? = null,
    ): Result<PaymentCheckoutResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeCurr = payCurrency?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            val body = JSONObject().apply {
                put("plan_id", plan.id)
                if (safeCurr != null) put("pay_currency", safeCurr)
                if (!renewLicenseKey.isNullOrBlank()) put("renew_license_key", LicenseStore.normalizeKey(renewLicenseKey))
            }
            val res = openRequest(
                urlStr = "${backendBase()}/v1/checkout/invoice",
                method = "POST",
                bearerToken = idToken,
                checkoutToken = checkoutToken,
                licenseKey = renewLicenseKey,
                jsonBody = body,
            )
            PaymentCheckoutResult(
                orderId = res.optString("order_id"),
                plan = plan,
                payCurrency = safeCurr ?: "any",
                checkoutToken = res.optString("checkout_token").ifBlank { checkoutToken },
                invoiceUrl = res.optString("invoice_url").takeIf { it.startsWith("https://") },
                paymentId = res.optString("id").takeIf { it.isNotBlank() && it != "null" },
                paymentStatus = "waiting",
                isRenewal = !renewLicenseKey.isNullOrBlank(),
            )
        }
    }

    suspend fun createDirectPayment(
        plan: SubscriptionPlan,
        payCurrency: String,
        checkoutToken: String,
        renewLicenseKey: String? = null,
        idToken: String? = null,
    ): Result<PaymentCheckoutResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeCurr = payCurrency.trim().lowercase()
            require(safeCurr.isNotBlank()) { "Please select a cryptocurrency first." }
            val body = JSONObject().apply {
                put("plan_id", plan.id)
                put("pay_currency", safeCurr)
                if (!renewLicenseKey.isNullOrBlank()) put("renew_license_key", LicenseStore.normalizeKey(renewLicenseKey))
            }
            val res = openRequest(
                urlStr = "${backendBase()}/v1/checkout/payment",
                method = "POST",
                bearerToken = idToken,
                checkoutToken = checkoutToken,
                licenseKey = renewLicenseKey,
                jsonBody = body,
            )
            PaymentCheckoutResult(
                orderId = res.optString("order_id"),
                plan = plan,
                payCurrency = safeCurr,
                checkoutToken = res.optString("checkout_token").ifBlank { checkoutToken },
                paymentId = res.optString("payment_id").takeIf { it.isNotBlank() && it != "null" },
                payAddress = res.optString("pay_address").takeIf { it.isNotBlank() && it != "null" },
                payAmount = res.optDouble("pay_amount").takeIf { !it.isNaN() },
                payinExtraId = res.optString("payin_extra_id").takeIf { it.isNotBlank() && it != "null" },
                paymentStatus = res.optString("payment_status", "waiting"),
                network = res.optString("network").takeIf { it.isNotBlank() && it != "null" },
                isRenewal = !renewLicenseKey.isNullOrBlank(),
            )
        }
    }

    suspend fun pollPaymentStatus(
        paymentId: String,
        checkoutToken: String?,
        idToken: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeId = URLEncoder.encode(paymentId.trim(), "UTF-8")
            val json = openRequest(
                "${backendBase()}/v1/payment/$safeId",
                bearerToken = idToken,
                checkoutToken = checkoutToken,
            )
            json.optString("payment_status", "waiting")
        }
    }

    suspend fun retrieveOrderKey(
        orderId: String,
        checkoutToken: String?,
        idToken: String? = null,
    ): Result<RetrievedOrderResult> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("order_id", orderId.trim())
                if (!checkoutToken.isNullOrBlank()) put("checkout_token", checkoutToken.trim())
            }
            val json = openRequest(
                urlStr = "${backendBase()}/v1/order/retrieve-key",
                method = "POST",
                bearerToken = idToken,
                checkoutToken = checkoutToken,
                jsonBody = body,
            )
            RetrievedOrderResult(
                orderId = json.optString("orderId", orderId),
                planId = json.optString("planId", "pro_12m"),
                paymentStatus = json.optString("paymentStatus", "waiting"),
                fulfilled = json.optBoolean("fulfilled", false),
                keyHint = json.optString("keyHint").takeIf { it.isNotBlank() && it != "null" },
                licenseKey = json.optString("licenseKey").takeIf { it.isNotBlank() && it != "null" },
            )
        }
    }

    suspend fun activateLicense(
        licenseKey: String,
        device: LicenseDevicePayload,
    ): Result<LicenseSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("deviceId", device.deviceId)
                put("deviceName", device.deviceName)
                put("model", device.model)
                put("androidVersion", device.androidVersion)
            }
            val json = openRequest(
                urlStr = "${backendBase()}/v1/license/activate",
                method = "POST",
                licenseKey = licenseKey,
                jsonBody = body,
            )
            parseLicenseSnapshot(json)
        }
    }

    suspend fun fetchLicenseStatus(licenseKey: String): Result<LicenseSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val json = openRequest(
                urlStr = "${backendBase()}/v1/license/status",
                method = "GET",
                licenseKey = licenseKey,
            )
            parseLicenseSnapshot(json)
        }
    }

    suspend fun removeLicenseDevice(licenseKey: String, deviceId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val safeId = URLEncoder.encode(deviceId.trim(), "UTF-8")
            openRequest(
                urlStr = "${backendBase()}/v1/license/devices/$safeId",
                method = "DELETE",
                licenseKey = licenseKey,
            )
            Unit
        }
    }

    suspend fun linkLicenseToGoogle(licenseKey: String, idToken: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("licenseKey", LicenseStore.normalizeKey(licenseKey))
            }
            val json = openRequest(
                urlStr = "${backendBase()}/v1/license/link",
                method = "POST",
                bearerToken = idToken,
                licenseKey = licenseKey,
                jsonBody = body,
            )
            json.optString("planId", "pro_12m")
        }
    }

    private fun parseLicenseSnapshot(json: JSONObject): LicenseSnapshot {
        val devArr = json.optJSONArray("devices")
        val devices = buildList {
            if (devArr != null) {
                for (i in 0 until devArr.length()) {
                    val obj = devArr.optJSONObject(i) ?: continue
                    add(
                        LicenseDevice(
                            deviceId = obj.optString("deviceId"),
                            deviceName = obj.optString("deviceName", "Android Device"),
                            model = obj.optString("model"),
                            androidVersion = obj.optString("androidVersion"),
                            lastActiveAtIso = obj.optString("lastActiveAt").takeIf { it.isNotBlank() && it != "null" },
                        )
                    )
                }
            }
        }
        return LicenseSnapshot(
            active = json.optBoolean("active", false),
            planId = json.optString("planId", "free"),
            status = json.optString("status", "inactive"),
            keyHint = json.optString("keyHint"),
            deviceLimit = json.optInt("deviceLimit", 0),
            expiresAtIso = json.optString("expiresAt").takeIf { it.isNotBlank() && it != "null" },
            claimedByUid = json.optString("claimedByUid").takeIf { it.isNotBlank() && it != "null" },
            devices = devices,
        )
    }
}
