package kittoku.osc.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kittoku.osc.billing.AvailableCryptoInfo
import kittoku.osc.billing.CryptoCurrencyInfo
import kittoku.osc.billing.LicenseStore
import kittoku.osc.billing.PRO_MAX_DEVICES
import kittoku.osc.billing.SubscriptionPlan
import kittoku.osc.ui.theme.LocalSignalColors
import kittoku.osc.ui.theme.MonoSmallTextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CryptoPickerSheet(
    plan: SubscriptionPlan,
    catalogCoins: List<AvailableCryptoInfo>,
    allCurrencies: List<CryptoCurrencyInfo>,
    selectedCode: String?,
    onSelect: (code: String, name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val signalColors = LocalSignalColors.current

    val cleanQuery = query.trim().lowercase()
    val eligible = remember(catalogCoins, plan, cleanQuery) {
        catalogCoins
            .filter { it.isEligibleFor(plan) }
            .filter {
                cleanQuery.isEmpty() ||
                    it.code.lowercase().contains(cleanQuery) ||
                    it.name.lowercase().contains(cleanQuery) ||
                    it.network.lowercase().contains(cleanQuery)
            }
    }
    val tooHigh = remember(catalogCoins, plan, cleanQuery) {
        catalogCoins
            .filter { !it.isEligibleFor(plan) }
            .filter {
                cleanQuery.isEmpty() ||
                    it.code.lowercase().contains(cleanQuery) ||
                    it.name.lowercase().contains(cleanQuery) ||
                    it.network.lowercase().contains(cleanQuery)
            }
    }
    val otherCurrencies = remember(allCurrencies, catalogCoins, cleanQuery) {
        val checkedCodes = catalogCoins.map { it.code.lowercase() }.toSet()
        allCurrencies
            .filter { it.code.lowercase() !in checkedCodes }
            .filter {
                cleanQuery.isEmpty() ||
                    it.code.lowercase().contains(cleanQuery) ||
                    it.name.lowercase().contains(cleanQuery) ||
                    it.network.lowercase().contains(cleanQuery)
            }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Choose Crypto for ${plan.title} (${plan.priceDisplay})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Coins are checked against live floating-rate minimums so your payment succeeds smoothly.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search LTC, TRX, USDT, SOL, BTC…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("crypto_search_input"),
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (eligible.isNotEmpty()) {
                    item {
                        Text(
                            text = "ELIGIBLE FOR ${plan.priceDisplay} (${eligible.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = signalColors.connected,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                        )
                    }
                    items(eligible, key = { "ok_${it.code}" }) { coin ->
                        val minLabel = coin.minEur?.let { "min €${String.format(Locale.US, "%.2f", it)}" } ?: "Low min"
                        CoinRow(
                            code = coin.tickerUpper,
                            name = coin.name,
                            badge = coin.networkBadge,
                            rightLabel = minLabel,
                            isEligible = true,
                            isSelected = coin.code.equals(selectedCode, ignoreCase = true),
                            onClick = {
                                onSelect(coin.code, coin.name)
                                onDismiss()
                            },
                        )
                    }
                }

                if (tooHigh.isNotEmpty()) {
                    item {
                        Text(
                            text = "MINIMUM ABOVE ${plan.priceDisplay} (${tooHigh.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                        )
                    }
                    items(tooHigh, key = { "high_${it.code}" }) { coin ->
                        val minLabel = coin.minEur?.let { "min €${String.format(Locale.US, "%.2f", it)}" } ?: "Higher min"
                        CoinRow(
                            code = coin.tickerUpper,
                            name = coin.name,
                            badge = coin.networkBadge,
                            rightLabel = minLabel,
                            isEligible = false,
                            isSelected = coin.code.equals(selectedCode, ignoreCase = true),
                            onClick = {
                                onSelect(coin.code, coin.name)
                                onDismiss()
                            },
                        )
                    }
                }

                if (otherCurrencies.isNotEmpty()) {
                    item {
                        Text(
                            text = "MORE SUPPORTED COINS (${otherCurrencies.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                        )
                    }
                    items(otherCurrencies, key = { "all_${it.code}" }) { coin ->
                        CoinRow(
                            code = coin.tickerUpper,
                            name = coin.name,
                            badge = coin.networkBadge,
                            rightLabel = "Tap to quote",
                            isEligible = true,
                            isSelected = coin.code.equals(selectedCode, ignoreCase = true),
                            onClick = {
                                onSelect(coin.code, coin.name)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoinRow(
    code: String,
    name: String,
    badge: String,
    rightLabel: String,
    isEligible: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val signalColors = LocalSignalColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isEligible) signalColors.connectedSurface else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = code.take(3),
                    style = MonoSmallTextStyle,
                    fontWeight = FontWeight.Bold,
                    color = if (isEligible) signalColors.connected else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = code,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isEligible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (badge.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = rightLabel,
                style = MonoSmallTextStyle,
                color = if (isEligible) signalColors.connected else MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold,
            )
            if (isSelected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivateLicenseSheet(
    isLoading: Boolean,
    error: String?,
    onActivate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var keyInput by remember { mutableStateOf("") }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text(
                    text = "Activate License Key",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = "Paste your Gidor Pro key (GDR-XXXX-XXXX-XXXX-XXXX) to unlock unlimited traffic on this device. Up to $PRO_MAX_DEVICES devices per key.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = keyInput,
                onValueChange = { raw -> keyInput = LicenseStore.formatAsTyping(raw) },
                label = { Text("License Key") },
                placeholder = { Text("GDR-XXXX-XXXX-XXXX-XXXX") },
                singleLine = true,
                textStyle = MonoSmallTextStyle.copy(fontWeight = FontWeight.SemiBold),
                trailingIcon = {
                    IconButton(onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) {
                            keyInput = LicenseStore.formatAsTyping(pasted)
                        }
                    }) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste license key")
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("license_key_input"),
            )
            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { onActivate(keyInput) },
                enabled = !isLoading && LicenseStore.isValidFormat(keyInput),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_activate_license_button"),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Verifying…")
                } else {
                    Text("Activate on This Device")
                }
            }
        }
    }
}

@Composable
internal fun UnlimitedPolicyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gidor Pro Policy & Crypto Minimums") },
        text = {
            Text(
                "• Unlimited Traffic: There are no monthly GB caps or speed throttling tiers.\n" +
                    "• 10 Devices: Share one GDR license key across up to 10 phones or tablets. Remove old devices anytime.\n" +
                    "• Privacy-First: You never need to create an account or give an email. Only a SHA-256 hash of your key is stored on our servers.\n" +
                    "• Lower Minimums: Checkout uses floating exchange rates (EUR pricing) so low-fee coins like LTC, TRX, XLM, DOGE, and USDT-TRC20 can cover plans starting at €0.99 when network conditions allow."
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Got it") }
        },
    )
}

@Composable
internal fun RemoveLocalLicenseDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove License From This Device?") },
        text = {
            Text("This only clears the saved key from this phone. Make sure you copied your GDR-XXXX-XXXX-XXXX-XXXX key so you can re-activate anytime.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) {
                Text("Remove")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
