package kittoku.osc.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.compose.AsyncImage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kittoku.osc.R
import kittoku.osc.billing.BillingUiState
import kittoku.osc.billing.GatewayConfigMode
import kittoku.osc.billing.PRO_MAX_DEVICES
import kittoku.osc.billing.SubscriptionPlan
import kittoku.osc.billing.SubscriptionRepository
import kittoku.osc.billing.SubscriptionViewModel
import kittoku.osc.billing.attemptAutoSignIn
import kittoku.osc.billing.onGoogleSignInClicked
import kittoku.osc.billing.signOutUser
import kittoku.osc.ui.components.MinimalCard
import kittoku.osc.ui.components.SectionHeader
import kittoku.osc.ui.components.StatusBadge
import kittoku.osc.ui.components.TagChip
import kittoku.osc.ui.theme.LocalSignalColors
import kittoku.osc.ui.theme.MonoSmallTextStyle
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SubscriptionScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var authError by remember { mutableStateOf<String?>(null) }
    var isSigningIn by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
            )
        }
    }

    val user = currentUser
    if (user == null) {
        SubscriptionSignedOutContent(
            isSigningIn = isSigningIn,
            authError = authError,
            onSignInClick = {
                isSigningIn = true
                authError = null
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = {
                        isSigningIn = false
                        currentUser = Firebase.auth.currentUser
                    },
                    onAuthError = { msg ->
                        isSigningIn = false
                        authError = msg
                    },
                    onAuthCancelled = { isSigningIn = false },
                )
            },
            modifier = modifier,
        )
    } else {
        key(user.uid) {
            val subVm: SubscriptionViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        SubscriptionViewModel(
                            userId = user.uid,
                            repository = SubscriptionRepository(context.applicationContext),
                            appContext = context.applicationContext,
                        )
                    }
                },
            )
            SubscriptionSignedInContent(
                user = user,
                viewModel = subVm,
                onSignOut = {
                    signOutUser(credentialManager, scope) {
                        currentUser = null
                    }
                },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun SubscriptionHeroBanner(
    badgeText: String,
    headline: String,
    subtitle: String,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_pro_hero_banner)
    } else {
        null
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(24.dp)),
    ) {
        AsyncImage(
            model = R.drawable.img_pro_hero_banner,
            contentDescription = "Gidor Pro encrypted network banner",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xEE050A0E),
                            Color(0xCC061712),
                            Color(0x44050A0E),
                        )
                    )
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0x3310B981),
                border = BorderStroke(1.dp, Color(0x8810B981)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = Color(0xFF6EE7B7),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFD1FAE5),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD1FAE5),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SubscriptionSignedOutContent(
    isSigningIn: Boolean,
    authError: String?,
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showTrafficPolicy by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SubscriptionHeroBanner(
                    badgeText = "GIDOR PRO · CRYPTO SUBSCRIPTIONS",
                    headline = "Unlimited Traffic. 10 Devices.",
                    subtitle = "Pay with any supported cryptocurrency via NOWPayments. Sync your plan across 10 devices seamlessly.",
                )
            }

            item {
                PlanComparisonSection(
                    selectedPlan = SubscriptionPlan.PRO_12M,
                    onSelectPlan = {},
                    onShowTrafficPolicy = { showTrafficPolicy = true },
                    interactive = false,
                )
            }

            item {
                MinimalCard {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            Column {
                                Text(
                                    text = "Sign in to Subscribe",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Syncs your Pro status & 10 devices in Firestore",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (!authError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = authError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        Button(
                            onClick = onSignInClick,
                            enabled = !isSigningIn,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("google_sign_in_button"),
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondary,
                                )
                            } else {
                                Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sign in with Google", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        Text(
                            text = "Note: Email & password login requires enabling the Email/Password provider in your Firebase Console.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { ProPerksCard() }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showTrafficPolicy) {
        VpnGateTrafficPolicySheet(onDismiss = { showTrafficPolicy = false })
    }
}

@Composable
private fun SubscriptionSignedInContent(
    user: FirebaseUser,
    viewModel: SubscriptionViewModel,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val signalColors = LocalSignalColors.current
    val checkoutState by viewModel.checkoutState.collectAsStateWithLifecycle()
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()

    var showTrafficPolicy by remember { mutableStateOf(false) }
    var showCryptoPicker by remember { mutableStateOf(false) }

    val account = (accountState as? BillingUiState.Success)?.data
    val orders = (ordersState as? BillingUiState.Success)?.data.orEmpty()
    val devices = (devicesState as? BillingUiState.Success)?.data.orEmpty()
    val isPro = account?.activePlan == true

    val openUrl: (String) -> Unit = { url ->
        val safe = url.trim()
        if (safe.startsWith("https://") || safe.startsWith("http://")) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, safe.toUri())) }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SubscriptionHeroBanner(
                    badgeText = if (isPro) "PRO ACTIVE · 10 DEVICES" else "GIDOR PRO · NOWPAYMENTS",
                    headline = if (isPro) "Your Pro Access is Active" else "Unlimited Traffic. 10 Devices.",
                    subtitle = if (isPro) {
                        val exp = account?.subscriptionExpiresAt?.toDate()?.let {
                            SimpleDateFormat("MMM d, yyyy", Locale.US).format(it)
                        }
                        "Active plan${exp?.let { " until $it" } ?: ""} · Unlimited VPN traffic on up to 10 devices."
                    } else {
                        "Pick 3 or 12 months and pay securely with all NOWPayments cryptocurrencies."
                    },
                )
            }

            // Account card
            item {
                MinimalCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (isPro) signalColors.connectedSurface else MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = (user.displayName ?: user.email ?: "G").take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isPro) signalColors.connected else MaterialTheme.colorScheme.secondary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName?.takeIf { it.isNotBlank() } ?: "Gidor Member",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = user.email.orEmpty(),
                                    style = MonoSmallTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusBadge(
                                label = if (isPro) "PRO" else "FREE",
                                color = if (isPro) signalColors.connected else MaterialTheme.colorScheme.onSurfaceVariant,
                                containerColor = if (isPro) signalColors.connectedSurface else MaterialTheme.colorScheme.surfaceVariant,
                                showDot = isPro,
                            )
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier.testTag("sign_out_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Logout,
                                    contentDescription = "Sign out",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Gateway configuration notice
            if (checkoutState.gatewayMode != GatewayConfigMode.BACKEND_PRODUCTION) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = signalColors.connectingSurface,
                        border = BorderStroke(1.dp, signalColors.connecting.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = if (checkoutState.gatewayMode == GatewayConfigMode.NOT_CONFIGURED) Icons.Rounded.Info else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = signalColors.connecting,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (checkoutState.gatewayMode == GatewayConfigMode.NOT_CONFIGURED) {
                                    "To activate live crypto payments, add GIDOR_BILLING_BASE_URL (recommended) or NOWPAYMENTS_API_KEY in AI Studio Secrets."
                                } else {
                                    "Prototype mode active: using NOWPAYMENTS_API_KEY directly. For production IPN activation, deploy /backend/nowpayments-worker.js and set GIDOR_BILLING_BASE_URL."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Active checkout status
            checkoutState.activeCheckout?.let { checkout ->
                item {
                    ActiveCheckoutCard(
                        checkout = checkout,
                        liveStatus = checkoutState.livePaymentStatus,
                        onRefreshStatus = { viewModel.checkPaymentNow() },
                        onOpenInvoice = openUrl,
                        onDismiss = { viewModel.dismissCheckout() },
                    )
                }
            }

            // Plans section
            item {
                PlanComparisonSection(
                    selectedPlan = checkoutState.selectedPlan,
                    onSelectPlan = { viewModel.selectPlan(it) },
                    onShowTrafficPolicy = { showTrafficPolicy = true },
                    interactive = true,
                )
            }

            // Crypto selector & checkout
            item {
                SectionHeader(title = "Pay with Cryptocurrency", trailing = "NOWPAYMENTS")
                MinimalCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = checkoutState.currencies.isNotEmpty()) { showCryptoPicker = true }
                                .testTag("crypto_picker_button"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CurrencyBitcoin,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column {
                                        val selected = checkoutState.selectedCurrency
                                        Text(
                                            text = when {
                                                checkoutState.isLoadingCurrencies -> "Loading supported cryptos…"
                                                selected != null -> "${selected.tickerUpper} · ${selected.name}"
                                                checkoutState.gatewayMode == GatewayConfigMode.NOT_CONFIGURED -> "Set NOWPayments secret to load coins"
                                                else -> "Select cryptocurrency"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        val sub = when {
                                            checkoutState.isLoadingQuote -> "Estimating exact amount…"
                                            checkoutState.quote?.estimatedAmount != null ->
                                                "≈ ${String.format(Locale.US, "%.6f", checkoutState.quote!!.estimatedAmount)} ${selected?.tickerUpper.orEmpty()}"
                                            checkoutState.currencies.isNotEmpty() ->
                                                "${checkoutState.currencies.size} cryptocurrencies available"
                                            else -> "Supports BTC, ETH, USDT, LTC, SOL, XMR & more"
                                        }
                                        Text(
                                            text = sub,
                                            style = MonoSmallTextStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (checkoutState.currencies.isNotEmpty()) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                                } else if (checkoutState.gatewayMode != GatewayConfigMode.NOT_CONFIGURED && !checkoutState.isLoadingCurrencies) {
                                    IconButton(onClick = { viewModel.loadCurrencies() }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Retry loading coins")
                                    }
                                }
                            }
                        }

                        if (!checkoutState.currenciesError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = checkoutState.currenciesError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        // Minimum amount warning if coin min exceeds plan price
                        val quote = checkoutState.quote
                        if (quote != null && !quote.eligibleForPlan && quote.minAmountUsd != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = signalColors.connectingSurface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "${quote.currencyCode.uppercase()} minimum is ~$${String.format(Locale.US, "%.2f", quote.minAmountUsd)}. For ${checkoutState.selectedPlan.priceDisplay}, choose a low-minimum coin like USDT-TRC20, LTC, TRX, or SOL.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        AnimatedVisibility(visible = !checkoutState.checkoutError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = checkoutState.checkoutError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { viewModel.startDirectPayment() },
                            enabled = !checkoutState.isCreatingCheckout && checkoutState.gatewayMode != GatewayConfigMode.NOT_CONFIGURED,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("pay_crypto_direct_button"),
                        ) {
                            if (checkoutState.isCreatingCheckout) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSecondary)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = "Pay ${checkoutState.selectedPlan.priceDisplay} with ${checkoutState.selectedCurrency?.tickerUpper ?: "Crypto"}",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        OutlinedButton(
                            onClick = { viewModel.startInvoiceCheckout(openUrl) },
                            enabled = !checkoutState.isCreatingCheckout && checkoutState.gatewayMode != GatewayConfigMode.NOT_CONFIGURED,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pay_hosted_invoice_button"),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Hosted NOWPayments Invoice")
                        }
                    }
                }
            }

            item { ProPerksCard() }

            item {
                SectionHeader(title = "Your Devices", trailing = "${devices.size}/$PRO_MAX_DEVICES")
                DevicesListCard(devices = devices)
            }

            item {
                SectionHeader(title = "Recent Orders")
                OrdersListCard(orders = orders, onOpenInvoice = openUrl)
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showTrafficPolicy) {
        VpnGateTrafficPolicySheet(onDismiss = { showTrafficPolicy = false })
    }
    if (showCryptoPicker) {
        CryptoPickerSheet(
            currencies = checkoutState.currencies,
            selectedCode = checkoutState.selectedCurrency?.code,
            onSelect = { viewModel.selectCurrency(it) },
            onDismiss = { showCryptoPicker = false },
        )
    }
}

@Composable
private fun PlanComparisonSection(
    selectedPlan: SubscriptionPlan,
    onSelectPlan: (SubscriptionPlan) -> Unit,
    onShowTrafficPolicy: () -> Unit,
    interactive: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "CHOOSE YOUR PLAN",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onShowTrafficPolicy)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("traffic_policy_help_button"),
            ) {
                Text(
                    text = "Unlimited traffic",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.HelpOutline,
                    contentDescription = "Explain VPN Gate traffic policies",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubscriptionPlan.entries.forEach { plan ->
                PlanOptionCard(
                    plan = plan,
                    selected = selectedPlan == plan,
                    onClick = { if (interactive) onSelectPlan(plan) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PlanOptionCard(
    plan: SubscriptionPlan,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val signalColors = LocalSignalColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("plan_card_${plan.id}"),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) signalColors.connectedSurface.copy(alpha = if (signalColors.isDark) 0.55f else 0.7f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) signalColors.connected else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = plan.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected plan",
                        tint = signalColors.connected,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (plan.badge != null) {
                TagChip(text = plan.badge)
            } else {
                Spacer(Modifier.height(18.dp))
            }

            Text(
                text = plan.priceDisplay,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${plan.monthlyEquivalent} · ${plan.durationLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "∞ Unlimited traffic",
                style = MaterialTheme.typography.labelSmall,
                color = signalColors.connected,
            )
            Text(
                text = "Up to ${plan.deviceLimit} devices",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProPerksCard() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = "Included with Both Plans")
        MinimalCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PerkRow(Icons.Rounded.AllInclusive, "Unlimited VPN Traffic", "No monthly GB caps across volunteer vpngate.net relays.")
                PerkRow(Icons.Rounded.Devices, "10 Different Devices", "Use one subscription across phones and tablets synced via Firestore.")
                PerkRow(Icons.Rounded.CurrencyBitcoin, "All Supported Cryptos", "Pay with BTC, ETH, USDT, LTC, SOL, TRX, XMR & every NOWPayments coin.")
                PerkRow(Icons.Rounded.Bolt, "Verified Activation", "Automatic HMAC-SHA512 webhook verification activates Pro securely.")
            }
        }
    }
}

@Composable
private fun PerkRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
