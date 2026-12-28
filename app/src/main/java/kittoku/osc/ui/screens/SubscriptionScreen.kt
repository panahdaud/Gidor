package kittoku.osc.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kittoku.osc.billing.GatewayConfigMode
import kittoku.osc.billing.LicenseStore
import kittoku.osc.billing.LicenseViewModel
import kittoku.osc.billing.SubscriptionPlan
import kittoku.osc.billing.onGoogleSignInClicked
import kittoku.osc.ui.components.MinimalCard
import kittoku.osc.ui.components.SectionHeader
import kittoku.osc.ui.theme.LocalSignalColors
import kittoku.osc.ui.theme.MonoSmallTextStyle
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale

@Composable
fun SubscriptionScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val licenseVm: LicenseViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LicenseViewModel(appContext = context.applicationContext) as T
        }
    )

    val state by licenseVm.state.collectAsStateWithLifecycle()
    val currentDeviceId = remember(context) { LicenseStore.currentDevicePayload(context).deviceId }
    val eligibleForSelected = remember(state.availableCatalog, state.selectedPlan) {
        state.eligibleCoinsFor(state.selectedPlan)
    }

    var showPolicyDialog by remember { mutableStateOf(false) }
    var showCryptoPicker by remember { mutableStateOf(false) }
    var showActivateSheet by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }
    var googleUserEmail by remember { mutableStateOf(runCatching { Firebase.auth.currentUser?.email }.getOrNull()) }

    val copyToClipboard: (String, String) -> Unit = { label, value ->
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    val openHttpsUrl: (String) -> Unit = { url ->
        if (url.startsWith("https://")) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                .onFailure { Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show() }
        }
    }

    val triggerGoogleLink: () -> Unit = {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        if (currentUser != null) {
            scope.launch {
                val token = runCatching { currentUser.getIdToken(false).await().token }.getOrNull()
                if (!token.isNullOrBlank()) {
                    licenseVm.linkCurrentKeyToGoogle(token) { res ->
                        res.onSuccess {
                            Toast.makeText(context, "License key backed up to Google!", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Backup failed", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        } else {
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
                    googleUserEmail = user?.email
                    if (user != null && state.licenseKey != null) {
                        scope.launch {
                            val token = runCatching { user.getIdToken(false).await().token }.getOrNull()
                            if (!token.isNullOrBlank()) {
                                licenseVm.linkCurrentKeyToGoogle(token) { res ->
                                    res.onSuccess {
                                        Toast.makeText(context, "License key backed up to Google!", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Backup failed", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                    } else {
                        Toast.makeText(context, "Signed in with Google", Toast.LENGTH_SHORT).show()
                    }
                },
                onAuthError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() },
            )
        }
    }

    val signalColors = LocalSignalColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ProHeroBanner(
                    isProActive = state.snapshot.active,
                    onShowPolicy = { showPolicyDialog = true },
                )
            }

            if (state.gatewayMode != GatewayConfigMode.BACKEND_PRODUCTION) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = "Billing backend URL must use HTTPS. Check build configuration.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            // Newly issued license key celebratory banner
            state.newlyIssuedKey?.let { issued ->
                item {
                    NewlyIssuedKeyCard(
                        licenseKey = issued,
                        onCopy = { copyToClipboard("License Key", it) },
                        onDismiss = { licenseVm.dismissIssuedKeyBanner() },
                    )
                }
            }

            // Status / error banners
            state.licenseMessage?.let { msg ->
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = signalColors.connectedSurface,
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = signalColors.connected, modifier = Modifier.size(18.dp))
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            state.licenseError?.let { err ->
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            // Active license card
            state.licenseKey?.let { savedKey ->
                item {
                    ActiveLicenseCard(
                        licenseKey = savedKey,
                        snapshot = state.snapshot,
                        currentDeviceId = currentDeviceId,
                        isRefreshing = state.isCheckingLicense,
                        isRenewalMode = state.isRenewalMode,
                        isGoogleSignedIn = googleUserEmail != null,
                        onCopyKey = { copyToClipboard("License Key", it) },
                        onRefresh = { licenseVm.refreshLicenseStatus() },
                        onToggleRenewal = { licenseVm.setRenewalMode(it) },
                        onRemoveDevice = { licenseVm.removeDevice(it) },
                        onLinkGoogle = triggerGoogleLink,
                        onRemoveLocally = { showRemoveDialog = true },
                    )
                }
            }

            // Active checkout card
            state.activeCheckout?.let { checkout ->
                item {
                    ActiveCheckoutCard(
                        checkout = checkout,
                        liveStatus = state.livePaymentStatus,
                        onCopy = copyToClipboard,
                        onOpenInvoice = openHttpsUrl,
                        onCheckStatus = { licenseVm.checkOrderNow() },
                        onDismiss = { licenseVm.dismissCheckout() },
                    )
                }
            }

            // Renewal mode banner
            if (state.isRenewalMode) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text(
                                text = "Extending your current key — extra days stack on top of your expiry date.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { licenseVm.setRenewalMode(false) }) {
                                Text("Buy New")
                            }
                        }
                    }
                }
            }

            // Plan section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionHeader("Choose Your Pro Plan")
                    TextButton(onClick = { licenseVm.loadCryptoData() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh Mins")
                    }
                }
            }

            items(SubscriptionPlan.entries, key = { it.id }) { plan ->
                val count = if (state.availableCatalog.coins.isNotEmpty()) {
                    state.eligibleCoinsFor(plan).size
                } else null
                PlanDiscountCard(
                    plan = plan,
                    selected = state.selectedPlan == plan,
                    eligibleCoinCount = count,
                    isLoadingCatalog = state.isLoadingCatalog,
                    onSelect = { licenseVm.selectPlan(plan) },
                )
            }

            // Available cryptos & checkout card
            item {
                MinimalCard(modifier = Modifier.testTag("crypto_checkout_card")) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Available Cryptos · ${state.selectedPlan.priceDisplay}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Floating rate selected automatically to keep payment minimums low.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = { showCryptoPicker = true },
                                modifier = Modifier.testTag("browse_all_cryptos_button"),
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("All")
                            }
                        }

                        if (state.isLoadingCatalog && eligibleForSelected.isEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 8.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Checking live minimum amounts for ${state.selectedPlan.priceDisplay}…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (eligibleForSelected.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(eligibleForSelected, key = { it.code }) { coin ->
                                    val selected = coin.code.equals(state.selectedCurrencyCode, ignoreCase = true)
                                    val minEurText = coin.minEur?.let {
                                        "min €${String.format(Locale.US, "%.2f", it)}"
                                    } ?: "eligible"
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { licenseVm.selectCoin(coin.code, coin.name) }
                                            .testTag("crypto_chip_${coin.code}"),
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            if (selected) 1.5.dp else 1.dp,
                                            if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = coin.tickerUpper,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = minEurText,
                                                style = MonoSmallTextStyle,
                                                color = signalColors.connected,
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Text(
                                    text = state.currenciesError
                                        ?: "No low-minimum coins returned yet for ${state.selectedPlan.priceDisplay}. Tap \"All\" to browse coins or try the 6-Month / 12-Month plan for wider coin support.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        // Selected coin live quote bar
                        state.selectedCurrencyCode?.let { coinCode ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CurrencyBitcoin,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Column {
                                            Text(
                                                text = "${state.selectedCurrencyName ?: coinCode.uppercase()} (${coinCode.uppercase()})",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            val minEur = state.selectedCoinMinEur
                                            Text(
                                                text = when {
                                                    state.isLoadingQuote -> "Fetching live quote…"
                                                    minEur != null -> "Live minimum ≈ €${String.format(Locale.US, "%.2f", minEur)}"
                                                    else -> "Tap Pay to lock floating rate"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    val est = state.quote?.estimatedAmount
                                    if (est != null) {
                                        Text(
                                            text = "≈ ${String.format(Locale.US, "%.6f", est)}",
                                            style = MonoSmallTextStyle,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }

                        if (!state.checkoutError.isNullOrBlank()) {
                            Text(
                                text = state.checkoutError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        val quoteBlocked = state.quote != null && !state.quote!!.eligibleForPlan
                        if (quoteBlocked) {
                            Text(
                                text = "Minimum for ${state.selectedCurrencyCode?.uppercase()} exceeds ${state.selectedPlan.priceDisplay}. Pick a lower-minimum coin (like LTC, TRX, XLM) or select a longer plan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Button(
                            onClick = { licenseVm.startDirectPayment() },
                            enabled = !state.isCreatingCheckout &&
                                state.selectedCurrencyCode != null &&
                                !quoteBlocked &&
                                state.gatewayMode == GatewayConfigMode.BACKEND_PRODUCTION,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("pay_direct_crypto_button"),
                        ) {
                            if (state.isCreatingCheckout) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Creating Payment…")
                            } else {
                                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (state.isRenewalMode) {
                                        "Extend ${state.selectedPlan.title} · ${state.selectedPlan.priceDisplay}"
                                    } else {
                                        "Get License Key · ${state.selectedPlan.priceDisplay}"
                                    },
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { licenseVm.startInvoiceCheckout(onOpenUrl = openHttpsUrl) },
                            enabled = !state.isCreatingCheckout &&
                                state.gatewayMode == GatewayConfigMode.BACKEND_PRODUCTION,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_hosted_invoice_button"),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Pay via Hosted Invoice (No Sign-In)")
                        }
                    }
                }
            }

            // Visual showcase + perks
            item { GlobalMultiDeviceCard() }
            item { ProPerksGrid() }

            // Activate existing key card
            item {
                MinimalCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Already have a license key?",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Enter your GDR-XXXX key to activate on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = { showActivateSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("open_activate_key_sheet_button"),
                        ) {
                            Text("Activate")
                        }
                    }
                }
            }

            // Optional Google backup card
            item {
                MinimalCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (googleUserEmail != null) "Google Backup Ready" else "Optional Google Backup",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = googleUserEmail ?: "Sign in with Google only if you want to back up your license key.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = triggerGoogleLink) {
                            Text(if (state.licenseKey != null) "Link" else "Sign In")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showPolicyDialog) {
        UnlimitedPolicyDialog(onDismiss = { showPolicyDialog = false })
    }
    if (showCryptoPicker) {
        CryptoPickerSheet(
            plan = state.selectedPlan,
            catalogCoins = state.availableCatalog.coins,
            allCurrencies = state.allCurrencies,
            selectedCode = state.selectedCurrencyCode,
            onSelect = { code, name -> licenseVm.selectCoin(code, name) },
            onDismiss = { showCryptoPicker = false },
        )
    }
    if (showActivateSheet) {
        ActivateLicenseSheet(
            isLoading = state.isCheckingLicense,
            error = state.licenseError,
            onActivate = { raw ->
                licenseVm.activateLicenseKey(raw) { res ->
                    if (res.isSuccess) showActivateSheet = false
                }
            },
            onDismiss = { showActivateSheet = false },
        )
    }
    if (showRemoveDialog) {
        RemoveLocalLicenseDialog(
            onConfirm = {
                licenseVm.signOutLicenseLocally()
                showRemoveDialog = false
            },
            onDismiss = { showRemoveDialog = false },
        )
    }
}
