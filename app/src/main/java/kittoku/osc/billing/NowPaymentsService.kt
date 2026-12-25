package kittoku.osc.billing

import kittoku.osc.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object NowPaymentsService {
    private const val DIRECT_API_BASE = "https://api.nowpayments.io/v1"
    private const val DEFAULT_BILLING_BASE_URL = "https://billing.gidor.co"

    private val POPULAR_ORDER = listOf(
        "usdttrc20", "usdcsol", "ltc", "trx", "usdtbsc", "usdcbsc",
        "sol", "doge", "xmr", "usdtmatic", "bnb", "ton", "btc", "eth", "usdterc20",
    )

    private fun cleanSecret(raw: String): String {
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
        get() = cleanSecret(BuildConfig.GIDOR_BILLING_BASE_URL).trimEnd('/')

    private val directApiKey: String
        get() = cleanSecret(BuildConfig.NOWPAYMENTS_API_KEY)

    val configMode: GatewayConfigMode
        get() = when {
            directApiKey.isNotBlank() && billingBaseUrl == DEFAULT_BILLING_BASE_URL -> GatewayConfigMode.DIRECT_PROTOTYPE
            billingBaseUrl.startsWith("https://") || billingBaseUrl.startsWith("http://") -> GatewayConfigMode.BACKEND_PRODUCTION
            directApiKey.isNotBlank() -> GatewayConfigMode.DIRECT_PROTOTYPE
            else -> GatewayConfigMode.NOT_CONFIGURED
        }

    private fun backendBase(): String = billingBaseUrl

    private fun openRequest(
        urlStr: String,
        method: String = "GET",
        apiKey: String? = null,
        bearerToken: String? = null,
        jsonBody: JSONObject? = null,
        readTimeoutMs: Int = 15_000,
    ): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = readTimeoutMs
            setRequestProperty("Accept", "application/json")
            if (!apiKey.isNullOrBlank()) setRequestProperty("x-api-key", apiKey)
            if (!bearerToken.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $bearerToken")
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
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching {
                    val obj = JSONObject(text)
                    obj.optString("message").ifBlank { obj.optString("error") }
                }.getOrDefault("").ifBlank { "HTTP $code" }
                throw IllegalStateException("NOWPayments error: $msg")
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: java.io.IOException) {
            if (urlStr.startsWith(DEFAULT_BILLING_BASE_URL)) {
                throw IllegalStateException(
                    "Billing server ($DEFAULT_BILLING_BASE_URL) isn't reachable yet. Deploy /backend/nowpayments-worker.js to that URL or set NOWPAYMENTS_API_KEY in Secrets for testing."
                )
            }
            throw e
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchCurrencies(): Result<List<CryptoCurrencyInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            when (configMode) {
                GatewayConfigMode.NOT_CONFIGURED ->
                    throw IllegalStateException("Configure GIDOR_BILLING_BASE_URL or NOWPAYMENTS_API_KEY in AI Studio Secrets.")
                GatewayConfigMode.BACKEND_PRODUCTION -> {
                    val json = openRequest("${backendBase()}/v1/currencies")
                    parseFullCurrencies(json)
                }
                GatewayConfigMode.DIRECT_PROTOTYPE -> {
                    val key = directApiKey
                    val fullRes = runCatching {
                        openRequest("$DIRECT_API_BASE/full-currencies", apiKey = key)
                    }.getOrNull()
                    if (fullRes != null && fullRes.has("currencies")) {
                        parseFullCurrencies(fullRes)
                    } else {
                        val simple = openRequest("$DIRECT_API_BASE/currencies", apiKey = key)
                        parseSimpleCurrencies(simple)
                    }
                }
            }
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
        return sortCurrencies(list)
    }

    private fun parseSimpleCurrencies(json: JSONObject): List<CryptoCurrencyInfo> {
        val arr: JSONArray = json.optJSONArray("currencies") ?: return emptyList()
        val list = mutableListOf<CryptoCurrencyInfo>()
        for (i in 0 until arr.length()) {
            val code = arr.optString(i).trim().lowercase()
            if (code.isNotBlank()) {
                list.add(CryptoCurrencyInfo(code = code, name = code.uppercase()))
            }
        }
        return sortCurrencies(list)
    }

    private fun sortCurrencies(raw: List<CryptoCurrencyInfo>): List<CryptoCurrencyInfo> {
        return raw.distinctBy { it.code }.sortedWith(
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
                when (configMode) {
                    GatewayConfigMode.NOT_CONFIGURED ->
                        throw IllegalStateException("Payment gateway not configured")
                    GatewayConfigMode.BACKEND_PRODUCTION -> {
                        val json = openRequest(
                            "${backendBase()}/v1/quote?plan_id=${plan.id}&currency=$encoded",
                            readTimeoutMs = 10_000,
                        )
                        val estObj = json.optJSONObject("estimate")
                        val minObj = json.optJSONObject("minAmount")
                        val estimated = estObj?.optDouble("estimated_amount")?.takeIf { !it.isNaN() }
                        val minCrypto = minObj?.optDouble("min_amount")?.takeIf { !it.isNaN() }
                        val minUsd = minObj?.optDouble("fiat_equivalent")?.takeIf { !it.isNaN() }
                        val eligible = minUsd == null || plan.priceUsd >= (minUsd - 0.01)
                        CryptoQuote(plan, safeCode, estimated, minCrypto, minUsd, eligible)
                    }
                    GatewayConfigMode.DIRECT_PROTOTYPE -> {
                        val key = directApiKey
                        val estObj = runCatching {
                            openRequest(
                                "$DIRECT_API_BASE/estimate?amount=${plan.priceUsd}&currency_from=usd&currency_to=$encoded",
                                apiKey = key,
                                readTimeoutMs = 8_000,
                            )
                        }.getOrNull()
                        val minObj = runCatching {
                            openRequest(
                                "$DIRECT_API_BASE/min-amount?currency_from=$encoded&currency_to=$encoded&fiat_equivalent=usd",
                                apiKey = key,
                                readTimeoutMs = 8_000,
                            )
                        }.getOrNull()
                        val estimated = estObj?.optDouble("estimated_amount")?.takeIf { !it.isNaN() }
                        val minCrypto = minObj?.optDouble("min_amount")?.takeIf { !it.isNaN() }
                        val minUsd = minObj?.optDouble("fiat_equivalent")?.takeIf { !it.isNaN() }
                        val eligible = minUsd == null || plan.priceUsd >= (minUsd - 0.01)
                        CryptoQuote(plan, safeCode, estimated, minCrypto, minUsd, eligible)
                    }
                }
            }
        }

    suspend fun createInvoice(
        plan: SubscriptionPlan,
        payCurrency: String?,
        userId: String,
        idToken: String?,
    ): Result<PaymentCheckoutResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeCurr = payCurrency?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            when (configMode) {
                GatewayConfigMode.NOT_CONFIGURED ->
                    throw IllegalStateException("NOWPayments is not configured yet. Set GIDOR_BILLING_BASE_URL or NOWPAYMENTS_API_KEY in AI Studio Secrets.")
                GatewayConfigMode.BACKEND_PRODUCTION -> {
                    val token = idToken?.takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("Please sign in again to create an invoice.")
                    val body = JSONObject().apply {
                        put("plan_id", plan.id)
                        if (safeCurr != null) put("pay_currency", safeCurr)
                    }
                    val res = openRequest(
                        urlStr = "${backendBase()}/v1/invoice",
                        method = "POST",
                        bearerToken = token,
                        jsonBody = body,
                    )
                    PaymentCheckoutResult(
                        orderId = res.optString("order_id").ifBlank { "${userId}_${plan.id}_${System.currentTimeMillis()}" },
                        plan = plan,
                        payCurrency = safeCurr ?: "any",
                        invoiceUrl = res.optString("invoice_url").takeIf { it.isNotBlank() },
                        paymentId = res.optString("id").takeIf { it.isNotBlank() },
                        paymentStatus = "waiting",
                    )
                }
                GatewayConfigMode.DIRECT_PROTOTYPE -> {
                    val orderId = "${userId}_${plan.id}_${System.currentTimeMillis()}"
                    val body = JSONObject().apply {
                        put("price_amount", plan.priceUsd)
                        put("price_currency", "usd")
                        if (safeCurr != null) put("pay_currency", safeCurr)
                        put("order_id", orderId)
                        put("order_description", "Gidor Pro ${plan.title} - Unlimited Traffic (10 Devices)")
                        put("success_url", "https://gidor.co/payment-success")
                        put("cancel_url", "https://gidor.co/payment-cancelled")
                    }
                    val res = openRequest(
                        urlStr = "$DIRECT_API_BASE/invoice",
                        method = "POST",
                        apiKey = directApiKey,
                        jsonBody = body,
                    )
                    PaymentCheckoutResult(
                        orderId = orderId,
                        plan = plan,
                        payCurrency = safeCurr ?: "any",
                        invoiceUrl = res.optString("invoice_url").takeIf { it.isNotBlank() },
                        paymentId = res.optString("id").takeIf { it.isNotBlank() },
                        paymentStatus = "waiting",
                    )
                }
            }
        }
    }

    suspend fun createDirectPayment(
        plan: SubscriptionPlan,
        payCurrency: String,
        userId: String,
        idToken: String?,
    ): Result<PaymentCheckoutResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeCurr = payCurrency.trim().lowercase()
            require(safeCurr.isNotBlank()) { "Please select a cryptocurrency first." }
            when (configMode) {
                GatewayConfigMode.NOT_CONFIGURED ->
                    throw IllegalStateException("NOWPayments is not configured yet. Set GIDOR_BILLING_BASE_URL or NOWPAYMENTS_API_KEY in AI Studio Secrets.")
                GatewayConfigMode.BACKEND_PRODUCTION -> {
                    val token = idToken?.takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("Please sign in again to create a payment.")
                    val body = JSONObject().apply {
                        put("plan_id", plan.id)
                        put("pay_currency", safeCurr)
                    }
                    val res = openRequest(
                        urlStr = "${backendBase()}/v1/payment",
                        method = "POST",
                        bearerToken = token,
                        jsonBody = body,
                    )
                    PaymentCheckoutResult(
                        orderId = res.optString("order_id").ifBlank { "${userId}_${plan.id}_${System.currentTimeMillis()}" },
                        plan = plan,
                        payCurrency = safeCurr,
                        paymentId = res.optString("payment_id").takeIf { it.isNotBlank() },
                        payAddress = res.optString("pay_address").takeIf { it.isNotBlank() },
                        payAmount = res.optDouble("pay_amount").takeIf { !it.isNaN() },
                        payinExtraId = res.optString("payin_extra_id").takeIf { it.isNotBlank() && it != "null" },
                        paymentStatus = res.optString("payment_status", "waiting"),
                        network = res.optString("network").takeIf { it.isNotBlank() },
                    )
                }
                GatewayConfigMode.DIRECT_PROTOTYPE -> {
                    val orderId = "${userId}_${plan.id}_${System.currentTimeMillis()}"
                    val body = JSONObject().apply {
                        put("price_amount", plan.priceUsd)
                        put("price_currency", "usd")
                        put("pay_currency", safeCurr)
                        put("order_id", orderId)
                        put("order_description", "Gidor Pro ${plan.title} - Unlimited Traffic (10 Devices)")
                    }
                    val res = openRequest(
                        urlStr = "$DIRECT_API_BASE/payment",
                        method = "POST",
                        apiKey = directApiKey,
                        jsonBody = body,
                    )
                    PaymentCheckoutResult(
                        orderId = orderId,
                        plan = plan,
                        payCurrency = safeCurr,
                        paymentId = res.optString("payment_id").takeIf { it.isNotBlank() },
                        payAddress = res.optString("pay_address").takeIf { it.isNotBlank() },
                        payAmount = res.optDouble("pay_amount").takeIf { !it.isNaN() },
                        payinExtraId = res.optString("payin_extra_id").takeIf { it.isNotBlank() && it != "null" },
                        paymentStatus = res.optString("payment_status", "waiting"),
                        network = res.optString("network").takeIf { it.isNotBlank() },
                    )
                }
            }
        }
    }

    suspend fun pollPaymentStatus(
        paymentId: String,
        idToken: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeId = URLEncoder.encode(paymentId.trim(), "UTF-8")
            val json = when (configMode) {
                GatewayConfigMode.BACKEND_PRODUCTION ->
                    openRequest("${backendBase()}/v1/payment/$safeId", bearerToken = idToken)
                GatewayConfigMode.DIRECT_PROTOTYPE ->
                    openRequest("$DIRECT_API_BASE/payment/$safeId", apiKey = directApiKey)
                GatewayConfigMode.NOT_CONFIGURED ->
                    throw IllegalStateException("Gateway not configured")
            }
            json.optString("payment_status", "waiting")
        }
    }
}
