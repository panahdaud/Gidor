package kittoku.osc.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kittoku.osc.R
import kittoku.osc.billing.LicenseSnapshot
import kittoku.osc.billing.LicenseStore
import kittoku.osc.billing.PRO_MAX_DEVICES
import kittoku.osc.billing.PaymentCheckoutResult
import kittoku.osc.billing.SubscriptionPlan
import kittoku.osc.ui.components.HairlineDivider
import kittoku.osc.ui.components.MinimalCard
import kittoku.osc.ui.components.StatusBadge
import kittoku.osc.ui.theme.LocalSignalColors
import kittoku.osc.ui.theme.MonoSmallTextStyle
import kittoku.osc.ui.theme.MonoTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

internal object LicenseDateUtils {
    private fun parseIso(iso: String?): Date? {
        if (iso.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
        )
        for (pattern in patterns) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                if (pattern.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = runCatching { sdf.parse(iso) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun formatExpiryDate(iso: String?): String {
        val date = parseIso(iso) ?: return "—"
        return SimpleDateFormat("MMM d, yyyy", Locale.US).format(date)
    }

    fun daysRemaining(iso: String?): Int? {
        val date = parseIso(iso) ?: return null
        val diffMs = date.time - System.currentTimeMillis()
        if (diffMs <= 0L) return 0
        return max(1, ((diffMs + 86_399_999L) / 86_400_000L).toInt())
    }
}

@Composable
internal fun ProHeroBanner(
    isProActive: Boolean,
    onShowPolicy: () -> Unit,
) {
    val isPreview = LocalInspectionMode.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = R.drawable.img_gidor_pro_hero,
                contentDescription = "Gidor Pro encrypted tunnel shield",
                placeholder = if (isPreview) painterResource(R.drawable.img_gidor_pro_hero) else null,
                error = if (isPreview) painterResource(R.drawable.img_gidor_pro_hero) else null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF040D13).copy(alpha = 0.35f),
                                Color(0xFF040D13).copy(alpha = 0.88f),
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.55f)),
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
                                text = if (isProActive) "GIDOR PRO ACTIVE" else "UP TO 67% OFF · LAUNCH DEAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD1FAE5),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF07151E).copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    ) {
                        Text(
                            text = "?",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable(onClick = onShowPolicy)
                                .padding(horizontal = 15.dp, vertical = 10.dp)
                                .testTag("pro_policy_info_button"),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Unlimited Traffic.\nOne License Key.",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "No email or sign-in required. Instant activation across up to $PRO_MAX_DEVICES devices from €0.99.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.86f),
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeroStatPill(icon = Icons.Rounded.AllInclusive, text = "No Data Caps")
                        HeroStatPill(icon = Icons.Rounded.Devices, text = "10 Devices")
                        HeroStatPill(icon = Icons.Rounded.LockOpen, text = "No Sign-In")
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(icon: ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(13.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun NewlyIssuedKeyCard(
    licenseKey: String,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val signalColors = LocalSignalColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("newly_issued_key_card"),
        shape = RoundedCornerShape(20.dp),
        color = signalColors.connectedSurface,
        border = BorderStroke(1.5.dp, signalColors.connected.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = signalColors.connected)
                    Text(
                        text = "Payment Confirmed — Save Your Key!",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                }
            }
            Text(
                text = "For privacy, we do not store your plaintext license key on our servers. Copy and save it somewhere safe to activate on up to $PRO_MAX_DEVICES devices.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, signalColors.connected.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = licenseKey,
                        style = MonoTextStyle,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { onCopy(licenseKey) },
                        modifier = Modifier.testTag("copy_new_license_key_button"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy license key")
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActiveLicenseCard(
    licenseKey: String,
    snapshot: LicenseSnapshot,
    currentDeviceId: String,
    isRefreshing: Boolean,
    isRenewalMode: Boolean,
    isGoogleSignedIn: Boolean,
    onCopyKey: (String) -> Unit,
    onRefresh: () -> Unit,
    onToggleRenewal: (Boolean) -> Unit,
    onRemoveDevice: (String) -> Unit,
    onLinkGoogle: () -> Unit,
    onRemoveLocally: () -> Unit,
) {
    val signalColors = LocalSignalColors.current
    var revealKey by remember { mutableStateOf(false) }
    val plan = SubscriptionPlan.fromId(snapshot.planId)
    val daysLeft = remember(snapshot.expiresAtIso) { LicenseDateUtils.daysRemaining(snapshot.expiresAtIso) }
    val expiryFormatted = remember(snapshot.expiresAtIso) { LicenseDateUtils.formatExpiryDate(snapshot.expiresAtIso) }
    val deviceLimit = if (snapshot.deviceLimit > 0) snapshot.deviceLimit else PRO_MAX_DEVICES
    val deviceFraction = (snapshot.devices.size.toFloat() / deviceLimit.toFloat()).coerceIn(0f, 1f)

    MinimalCard(modifier = Modifier.testTag("active_license_card")) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (snapshot.active) signalColors.connectedSurface
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = if (snapshot.active) signalColors.connected else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column {
                        Text(
                            text = if (snapshot.active) {
                                "Gidor Pro · ${plan?.title ?: "Active"}"
                            } else {
                                "License Key (${snapshot.status.uppercase()})"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (snapshot.active && daysLeft != null) {
                                "$daysLeft days left · Expires $expiryFormatted"
                            } else if (snapshot.expiresAtIso != null) {
                                "Expired $expiryFormatted"
                            } else {
                                "Checking server status…"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                StatusBadge(
                    label = if (snapshot.active) "ACTIVE" else snapshot.status.uppercase(),
                    color = if (snapshot.active) signalColors.connected else MaterialTheme.colorScheme.error,
                    containerColor = if (snapshot.active) signalColors.connectedSurface else MaterialTheme.colorScheme.errorContainer,
                )
            }

            // Key box with reveal + copy
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (revealKey) licenseKey else LicenseStore.maskKey(licenseKey),
                        style = MonoSmallTextStyle,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { revealKey = !revealKey }) {
                        Icon(
                            imageVector = if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (revealKey) "Hide key" else "Reveal key",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = { onCopyKey(licenseKey) }) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy license key",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Device meter
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Active Devices",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${snapshot.devices.size} / $deviceLimit",
                        style = MonoSmallTextStyle,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                LinearProgressIndicator(
                    progress = { deviceFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }

            if (snapshot.devices.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.devices.forEach { dev ->
                        val isThisDevice = dev.deviceId == currentDeviceId
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = if (isThisDevice) signalColors.connected else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isThisDevice) "${dev.deviceName} (This device)" else dev.deviceName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Android ${dev.androidVersion.ifBlank { "?" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveDevice(dev.deviceId) },
                                    enabled = !isRefreshing,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RemoveCircleOutline,
                                        contentDescription = "Remove ${dev.deviceName}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("refresh_license_button"),
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Sync")
                }
                if (snapshot.active) {
                    Button(
                        onClick = { onToggleRenewal(!isRenewalMode) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRenewalMode) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                            contentColor = if (isRenewalMode) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("renew_license_toggle_button"),
                    ) {
                        Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isRenewalMode) "Renewing" else "Extend")
                    }
                }
            }

            HairlineDivider(modifier = Modifier.padding(horizontal = 0.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (snapshot.claimedByUid != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = signalColors.connected,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Backed up to Google",
                            style = MaterialTheme.typography.labelMedium,
                            color = signalColors.connected,
                        )
                    }
                } else {
                    TextButton(
                        onClick = onLinkGoogle,
                        modifier = Modifier.testTag("link_google_backup_button"),
                    ) {
                        Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isGoogleSignedIn) "Back up to Google" else "Optional Google Backup")
                    }
                }
                TextButton(
                    onClick = onRemoveLocally,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("remove_local_license_button"),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sign Out")
                }
            }
        }
    }
}

@Composable
internal fun PlanDiscountCard(
    plan: SubscriptionPlan,
    selected: Boolean,
    eligibleCoinCount: Int?,
    isLoadingCatalog: Boolean,
    onSelect: () -> Unit,
) {
    val signalColors = LocalSignalColors.current
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.secondary
        plan.highlightBadge == "BEST VALUE" -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f)
        else -> MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onSelect)
            .testTag("plan_card_${plan.id}"),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = plan.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = signalColors.connectedSurface,
                        ) {
                            Text(
                                text = plan.discountLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = signalColors.connected,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        plan.highlightBadge?.let { badge ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "${plan.durationLabel} · ${plan.tagline}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = plan.priceDisplay,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = plan.regularPriceDisplay,
                        style = MonoSmallTextStyle.copy(textDecoration = TextDecoration.LineThrough),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlanMetaTag(icon = Icons.Rounded.LocalOffer, text = plan.monthlyEquivalent)
                    PlanMetaTag(icon = Icons.Rounded.AllInclusive, text = "No limits")
                }
                val coinLabel = when {
                    isLoadingCatalog -> "Checking coins…"
                    eligibleCoinCount != null && eligibleCoinCount > 0 -> "$eligibleCoinCount cryptos eligible"
                    eligibleCoinCount == 0 -> "Use higher plan or invoice"
                    else -> "All live cryptos"
                }
                Text(
                    text = coinLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (eligibleCoinCount == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun PlanMetaTag(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.secondary)
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ActiveCheckoutCard(
    checkout: PaymentCheckoutResult,
    liveStatus: String?,
    onCopy: (String, String) -> Unit,
    onOpenInvoice: (String) -> Unit,
    onCheckStatus: () -> Unit,
    onDismiss: () -> Unit,
) {
    val signalColors = LocalSignalColors.current
    val statusText = (liveStatus ?: checkout.paymentStatus).uppercase()
    val statusColor = when (liveStatus?.lowercase()) {
        "finished", "confirmed" -> signalColors.connected
        "failed", "expired", "refunded" -> MaterialTheme.colorScheme.error
        else -> signalColors.connecting
    }
    val statusBg = when (liveStatus?.lowercase()) {
        "finished", "confirmed" -> signalColors.connectedSurface
        "failed", "expired", "refunded" -> MaterialTheme.colorScheme.errorContainer
        else -> signalColors.connectingSurface
    }

    MinimalCard(modifier = Modifier.testTag("active_checkout_card")) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (checkout.isRenewal) "Pending Renewal · ${checkout.plan.title}" else "Pending Order · ${checkout.plan.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${checkout.plan.priceDisplay} EUR · ${checkout.payCurrency.uppercase()}",
                        style = MonoSmallTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge(label = statusText, color = statusColor, containerColor = statusBg)
            }

            if (!checkout.payAddress.isNullOrBlank()) {
                CopyFieldBox(
                    label = "Send exactly ${checkout.payAmount ?: "quoted amount"} ${checkout.payCurrency.uppercase()}",
                    value = checkout.payAddress,
                    onCopy = { onCopy("Deposit address", checkout.payAddress) },
                )
            }
            if (!checkout.payinExtraId.isNullOrBlank()) {
                CopyFieldBox(
                    label = "Memo / Destination Tag (Required)",
                    value = checkout.payinExtraId,
                    onCopy = { onCopy("Memo / Tag", checkout.payinExtraId) },
                )
            }

            Text(
                text = "Floating-rate checkout lowers network minimums. Your Gidor license key appears automatically once the payment confirms.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!checkout.invoiceUrl.isNullOrBlank()) {
                    Button(
                        onClick = { onOpenInvoice(checkout.invoiceUrl) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Invoice")
                    }
                }
                OutlinedButton(
                    onClick = onCheckStatus,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("check_order_status_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Check")
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Dismiss Pending Order")
            }
        }
    }
}

@Composable
private fun CopyFieldBox(label: String, value: String, onCopy: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(value, style = MonoSmallTextStyle, color = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun GlobalMultiDeviceCard() {
    val isPreview = LocalInspectionMode.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = R.drawable.img_gidor_pro_global,
                contentDescription = "Global network across 10 devices",
                placeholder = if (isPreview) painterResource(R.drawable.img_gidor_pro_global) else null,
                error = if (isPreview) painterResource(R.drawable.img_gidor_pro_global) else null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF040D13).copy(alpha = 0.90f),
                                Color(0xFF040D13).copy(alpha = 0.42f),
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "ONE KEY · EVERY DEVICE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF6EE7B7),
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Protect up to 10 phones & tablets simultaneously",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(0.76f),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "No monthly bandwidth caps. Switch networks freely with zero throttling or sign-in walls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.84f),
                    modifier = Modifier.fillMaxWidth(0.80f),
                )
            }
        }
    }
}

@Composable
internal fun ProPerksGrid() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PerkTile(
                icon = Icons.Rounded.AllInclusive,
                title = "No Traffic Limits",
                subtitle = "Stream, browse, and download with zero data caps.",
                modifier = Modifier.weight(1f),
            )
            PerkTile(
                icon = Icons.Rounded.Devices,
                title = "10 Device Slots",
                subtitle = "Manage and revoke active devices anytime.",
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PerkTile(
                icon = Icons.Rounded.Shield,
                title = "Privacy-First Keys",
                subtitle = "Only a SHA-256 key hash is stored server-side.",
                modifier = Modifier.weight(1f),
            )
            PerkTile(
                icon = Icons.Rounded.Savings,
                title = "Lowest Coin Mins",
                subtitle = "Live floating-rate check shows every eligible coin.",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PerkTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
            }
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
