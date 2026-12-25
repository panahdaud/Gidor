package kittoku.osc.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kittoku.osc.billing.PRO_MAX_DEVICES
import kittoku.osc.billing.PaymentCheckoutResult
import kittoku.osc.billing.PaymentOrder
import kittoku.osc.billing.UserDevice
import kittoku.osc.ui.components.HairlineDivider
import kittoku.osc.ui.components.MinimalCard
import kittoku.osc.ui.components.StatusBadge
import kittoku.osc.ui.components.TagChip
import kittoku.osc.ui.theme.LocalSignalColors
import kittoku.osc.ui.theme.MonoSmallTextStyle
import kittoku.osc.ui.theme.MonoTextStyle

@Composable
internal fun ActiveCheckoutCard(
    checkout: PaymentCheckoutResult,
    liveStatus: String?,
    onRefreshStatus: () -> Unit,
    onOpenInvoice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val signalColors = LocalSignalColors.current
    val status = (liveStatus ?: checkout.paymentStatus).lowercase()
    val statusColor = when (status) {
        "finished", "confirmed" -> signalColors.connected
        "confirming", "sending", "partially_paid" -> signalColors.connecting
        "failed", "expired", "refunded" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
    val statusBg = when (status) {
        "finished", "confirmed" -> signalColors.connectedSurface
        "confirming", "sending", "partially_paid" -> signalColors.connectingSurface
        "failed", "expired", "refunded" -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_checkout_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, statusColor.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusBadge(
                    label = status.replace("_", " ").uppercase(),
                    color = statusColor,
                    containerColor = statusBg,
                    showDot = true,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close payment details")
                }
            }

            Text(
                text = "${checkout.plan.title} · ${checkout.plan.priceDisplay}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (checkout.payAmount != null && checkout.payAddress != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CopyFieldRow(
                            label = "SEND EXACT AMOUNT",
                            value = "${checkout.payAmount} ${checkout.payCurrency.uppercase()}",
                            onCopy = { copyToClipboard(context, "Amount", checkout.payAmount.toString()) },
                        )
                        HairlineDivider()
                        CopyFieldRow(
                            label = "DEPOSIT ADDRESS" + (checkout.network?.let { " ($it)" } ?: ""),
                            value = checkout.payAddress,
                            onCopy = { copyToClipboard(context, "Address", checkout.payAddress) },
                        )
                        if (!checkout.payinExtraId.isNullOrBlank()) {
                            HairlineDivider()
                            CopyFieldRow(
                                label = "MEMO / DESTINATION TAG",
                                value = checkout.payinExtraId,
                                onCopy = { copyToClipboard(context, "Memo", checkout.payinExtraId) },
                            )
                        }
                    }
                }
            }

            if (status == "finished") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = signalColors.connected,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Payment confirmed! Your Pro subscription updates automatically via Firestore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = signalColors.connected,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!checkout.paymentId.isNullOrBlank()) {
                    Button(
                        onClick = onRefreshStatus,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("check_payment_status_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check Status")
                    }
                }
                if (!checkout.invoiceUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onOpenInvoice(checkout.invoiceUrl) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("reopen_invoice_button"),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Invoice")
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyFieldRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MonoTextStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy $label",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun OrdersListCard(
    orders: List<PaymentOrder>,
    onOpenInvoice: (String) -> Unit,
) {
    MinimalCard {
        if (orders.isEmpty()) {
            Text(
                text = "No crypto invoices yet. Select a plan above to start.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            orders.take(5).forEachIndexed { idx, order ->
                if (idx > 0) HairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (order.planId == "pro_12m") "12 Months · $2.99" else "3 Months · $0.99",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${order.payCurrency.uppercase()} · ${order.orderId.takeLast(10)}",
                            style = MonoSmallTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TagChip(text = order.paymentStatus.uppercase())
                        if (!order.invoiceUrl.isNullOrBlank() && order.paymentStatus == "waiting") {
                            IconButton(onClick = { onOpenInvoice(order.invoiceUrl) }) {
                                Icon(
                                    Icons.Rounded.OpenInNew,
                                    contentDescription = "Open invoice",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DevicesListCard(devices: List<UserDevice>) {
    MinimalCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Devices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column {
                    Text(
                        text = "Synced Devices",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Up to $PRO_MAX_DEVICES different devices per subscription",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TagChip(text = "${devices.size}/$PRO_MAX_DEVICES")
        }

        devices.take(PRO_MAX_DEVICES).forEach { device ->
            HairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.deviceName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Android ${device.androidVersion}",
                        style = MonoSmallTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TagChip(text = "Active")
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
