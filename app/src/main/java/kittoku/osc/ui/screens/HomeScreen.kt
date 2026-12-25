package kittoku.osc.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timeline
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kittoku.osc.data.APP_DISPLAY_VERSION
import kittoku.osc.data.SpeedTestPhase
import kittoku.osc.data.SpeedTestResult
import kittoku.osc.ui.components.HairlineDivider
import kittoku.osc.ui.components.MinimalCard
import kittoku.osc.ui.components.MondiadHomeBanner
import kittoku.osc.ui.components.SectionHeader
import kittoku.osc.ui.components.StatusBadge
import kittoku.osc.ui.state.ActivityEvent
import kittoku.osc.ui.state.ActivityLevel
import kittoku.osc.ui.state.ConnectionState
import kittoku.osc.ui.state.OscUiState
import kittoku.osc.ui.state.TrafficMetrics
import kittoku.osc.ui.theme.LocalSignalColors
import kittoku.osc.ui.theme.MonoSmallTextStyle
import kittoku.osc.ui.theme.MonoTextStyle
import java.util.Locale

@Composable
fun HomeScreen(
    state: OscUiState,
    isDarkTheme: Boolean,
    validationError: String?,
    onDismissError: () -> Unit,
    onOpenMenu: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleConnection: () -> Unit,
    onTryNextServer: () -> Unit,
    onShuffleJpKr: () -> Unit,
    onRefreshPublicIp: () -> Unit,
    onRunSpeedTest: () -> Unit,
    onCancelSpeedTest: () -> Unit,
    onClearActivity: () -> Unit,
    onNavigateToServers: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val signalColors = LocalSignalColors.current
    val context = LocalContext.current

    val statusColor by animateColorAsState(
        targetValue = when (state.connectionState) {
            ConnectionState.CONNECTED -> signalColors.connected
            ConnectionState.CONNECTING -> signalColors.connecting
            ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(320),
        label = "statusColor",
    )

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top bar with Hamburger Menu on top-left
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onOpenMenu,
                            modifier = Modifier.testTag("hamburger_menu_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open menu",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (state.connectionState == ConnectionState.CONNECTED) {
                                        signalColors.connected
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (state.connectionState == ConnectionState.CONNECTED) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "Open SSTP",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "v$APP_DISPLAY_VERSION",
                                style = MonoSmallTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("home_theme_toggle_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(0.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Hero Connection Card (NO hostname shown — only flag & country name!)
            item {
                HeroConnectionCard(
                    state = state,
                    statusColor = statusColor,
                    onToggleConnection = onToggleConnection,
                    onTryNextServer = onTryNextServer,
                    onServerClick = onNavigateToServers,
                    onShuffleJpKr = onShuffleJpKr,
                )
            }

            // Inline Validation Banner
            item {
                AnimatedVisibility(
                    visible = !validationError.isNullOrEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = validationError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onDismissError) {
                                Text("OK", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Assigned Public VPN IP section (hides TLS session, routes, and internal 10.x.x.x IPs)
            item {
                AnimatedVisibility(
                    visible = state.connectionState != ConnectionState.DISCONNECTED || !state.displayPublicIp.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column {
                        SectionHeader(title = "Assigned Public IP", trailing = if (state.connectionState == ConnectionState.CONNECTED) "LIVE" else null)
                        PublicIpCard(
                            publicIp = state.displayPublicIp,
                            isResolving = state.isResolvingPublicIp,
                            onRefresh = onRefreshPublicIp,
                            onCopy = { label, value ->
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
                                Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }

            // Live Send & Receive Data Transfer Rate
            item {
                Column {
                    SectionHeader(title = "Live Transfer Rate", trailing = "RX / TX")
                    LiveTrafficCard(traffic = state.traffic)
                }
            }

            // Speed Test Card
            item {
                Column {
                    SectionHeader(title = "Speed Test")
                    SpeedTestCard(
                        result = state.speedTest,
                        onRunTest = onRunSpeedTest,
                        onCancel = onCancelSpeedTest,
                    )
                }
            }

            // Live Activity Section
            item {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "LIVE ACTIVITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.activityLog.isNotEmpty()) {
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onClearActivity)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    LiveActivityCard(events = state.activityLog)
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        MondiadHomeBanner()
    }
}

@Composable
private fun HeroConnectionCard(
    state: OscUiState,
    statusColor: Color,
    onToggleConnection: () -> Unit,
    onTryNextServer: () -> Unit,
    onServerClick: () -> Unit,
    onShuffleJpKr: () -> Unit,
) {
    val signalColors = LocalSignalColors.current
    val isConnecting = state.connectionState == ConnectionState.CONNECTING
    val isConnected = state.connectionState == ConnectionState.CONNECTED

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isConnecting) 1400 else 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseProgress",
    )

    val buttonScale by animateFloatAsState(
        targetValue = if (isConnected) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 360f),
        label = "buttonScale",
    )

    val glowColor = when (state.connectionState) {
        ConnectionState.CONNECTED -> signalColors.connected
        ConnectionState.CONNECTING -> signalColors.connecting
        ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
    }

    val buttonContainer by animateColorAsState(
        targetValue = when (state.connectionState) {
            ConnectionState.CONNECTED -> signalColors.connected
            ConnectionState.CONNECTING -> signalColors.connecting
            ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(280),
        label = "btnColor",
    )

    val statusText = when (state.connectionState) {
        ConnectionState.CONNECTED -> "Connected"
        ConnectionState.CONNECTING -> "Connecting…"
        ConnectionState.DISCONNECTED -> "Disconnected"
    }

    // Strictly hide server hostname: only show country flag and country name
    val activeServer = state.activeServer
    val countryLabel = when {
        activeServer != null -> "${activeServer.flag} ${activeServer.displayCountry}".trim()
        state.isLoadingServers -> "Selecting server…"
        state.hostname.isNotBlank() -> "Custom Location"
        else -> "No server selected"
    }

    val badgeContainer = when (state.connectionState) {
        ConnectionState.CONNECTED -> signalColors.connectedSurface
        ConnectionState.CONNECTING -> signalColors.connectingSurface
        ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.surfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (signalColors.isDark) 0.dp else 1.dp,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isConnected -> signalColors.connected.copy(alpha = 0.42f)
                isConnecting -> signalColors.connecting.copy(alpha = 0.36f)
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp, horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatusBadge(
                    label = when (state.connectionState) {
                        ConnectionState.CONNECTED -> "TUNNEL SECURE"
                        ConnectionState.CONNECTING -> "NEGOTIATING"
                        ConnectionState.DISCONNECTED -> "STANDBY"
                    },
                    color = statusColor,
                    containerColor = badgeContainer,
                    showDot = true,
                )

                // Hero Power Button with perfectly centered concentric orbits
                Box(
                    modifier = Modifier.size(164.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val buttonRadius = 48.dp.toPx()
                        val innerOrbitRadius = 60.dp.toPx()
                        val outerOrbitRadius = 74.dp.toPx()

                        if (isConnected || isConnecting) {
                            val alphaGlow = if (signalColors.isDark) 0.24f else 0.14f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(glowColor.copy(alpha = alphaGlow), Color.Transparent),
                                    center = center,
                                    radius = size.minDimension / 2f,
                                ),
                                radius = size.minDimension / 2f,
                                center = center,
                            )
                            drawCircle(
                                color = glowColor.copy(alpha = 0.22f),
                                radius = innerOrbitRadius,
                                center = center,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                            val ringRadius = buttonRadius + pulseProgress * (outerOrbitRadius - buttonRadius + 6.dp.toPx())
                            val ringAlpha = (1f - pulseProgress) * if (isConnecting) 0.5f else 0.32f
                            drawCircle(
                                color = glowColor.copy(alpha = ringAlpha),
                                radius = ringRadius,
                                center = center,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        } else {
                            drawCircle(
                                color = glowColor.copy(alpha = 0.32f),
                                radius = innerOrbitRadius,
                                center = center,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                            drawCircle(
                                color = glowColor.copy(alpha = 0.16f),
                                radius = outerOrbitRadius,
                                center = center,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                        }
                    }

                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(116.dp),
                            color = signalColors.connecting,
                            trackColor = signalColors.connectingSurface,
                            strokeWidth = 3.dp,
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .size(96.dp)
                            .scale(buttonScale)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleConnection)
                            .testTag("vpn_connect_button"),
                        shape = CircleShape,
                        color = buttonContainer,
                        shadowElevation = if (isConnected) 8.dp else 2.dp,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = if (state.connectionState == ConnectionState.DISCONNECTED) {
                                    "Connect VPN"
                                } else {
                                    "Disconnect VPN"
                                },
                                modifier = Modifier.size(38.dp),
                                tint = if (isConnected || isConnecting) Color.White else MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }

                // Connection status & Country (Flag + Name only)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AnimatedContent(
                        targetState = statusText,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
                        contentAlignment = Alignment.Center,
                        label = "statusHeadline",
                    ) { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Text(
                        text = countryLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onServerClick)
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }

                // Try Next Server button directly under connect button/status
                Button(
                    onClick = onTryNextServer,
                    enabled = state.servers.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("try_next_server_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Try Next Server",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                // Quick server selector & random JP/KR actions
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onServerClick)
                            .testTag("home_browse_servers_chip"),
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (state.servers.isNotEmpty()) "${state.servers.size} Servers" else "Servers",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    if (state.servers.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onShuffleJpKr)
                                .testTag("home_shuffle_jpkr_chip"),
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Random Japan or Korea server",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Random JP/KR",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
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
private fun PublicIpCard(
    publicIp: String?,
    isResolving: Boolean,
    onRefresh: () -> Unit,
    onCopy: (String, String) -> Unit,
) {
    MinimalCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "PUBLIC EXIT IP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isResolving && publicIp.isNullOrBlank()) {
                    Text(
                        text = "Resolving public IP…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = publicIp ?: "Unavailable",
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            IconButton(onClick = onRefresh, enabled = !isResolving) {
                if (isResolving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh public IP",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!publicIp.isNullOrBlank()) {
                IconButton(onClick = { onCopy("Public VPN IP", publicIp) }) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy public IP",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTrafficCard(traffic: TrafficMetrics) {
    val signalColors = LocalSignalColors.current
    val rxColor = signalColors.connected
    val txColor = MaterialTheme.colorScheme.tertiary

    MinimalCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RateTile(
                    label = "RECEIVE (RX)",
                    rate = formatRate(traffic.rxBytesPerSec),
                    total = formatBytes(traffic.sessionRxBytes),
                    icon = Icons.Rounded.ArrowDownward,
                    accent = rxColor,
                    modifier = Modifier.weight(1f),
                )
                RateTile(
                    label = "SEND (TX)",
                    rate = formatRate(traffic.txBytesPerSec),
                    total = formatBytes(traffic.sessionTxBytes),
                    icon = Icons.Rounded.ArrowUpward,
                    accent = txColor,
                    modifier = Modifier.weight(1f),
                )
            }

            // Minimal sparkline graph
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                val maxVal = maxOf(
                    traffic.rxHistory.maxOrNull() ?: 0L,
                    traffic.txHistory.maxOrNull() ?: 0L,
                    1024L,
                ).toFloat()

                fun drawSeries(values: List<Long>, color: Color) {
                    if (values.size < 2) return
                    val path = Path()
                    val stepX = size.width / (values.size - 1).coerceAtLeast(1)
                    values.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = size.height - (value.toFloat() / maxVal) * size.height
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                drawSeries(traffic.txHistory, txColor.copy(alpha = 0.85f))
                drawSeries(traffic.rxHistory, rxColor)
            }
        }
    }
}

@Composable
private fun RateTile(
    label: String,
    rate: String,
    total: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = accent)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = rate,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "Total $total",
                style = MonoSmallTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SpeedTestCard(
    result: SpeedTestResult,
    onRunTest: () -> Unit,
    onCancel: () -> Unit,
) {
    val isRunning = result.phase == SpeedTestPhase.PING ||
        result.phase == SpeedTestPhase.DOWNLOAD ||
        result.phase == SpeedTestPhase.UPLOAD

    val phaseText = when (result.phase) {
        SpeedTestPhase.IDLE -> "Ready to measure throughput"
        SpeedTestPhase.PING -> "Measuring latency…"
        SpeedTestPhase.DOWNLOAD -> "Testing download speed…"
        SpeedTestPhase.UPLOAD -> "Testing upload speed…"
        SpeedTestPhase.DONE -> "Test complete"
        SpeedTestPhase.ERROR -> result.errorMessage ?: "Test failed"
    }

    MinimalCard {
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = phaseText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (result.phase == SpeedTestPhase.ERROR) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isRunning) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("Stop", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Button(
                        onClick = onRunTest,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("run_speed_test_button"),
                    ) {
                        Text("Run Test", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (isRunning) {
                LinearProgressIndicator(
                    progress = { result.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpeedMetricBox(
                    label = "PING",
                    value = result.pingMs?.toString() ?: "—",
                    unit = "ms",
                    modifier = Modifier.weight(1f),
                )
                SpeedMetricBox(
                    label = "DOWNLOAD",
                    value = result.downloadMbps?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    unit = "Mbps",
                    modifier = Modifier.weight(1f),
                )
                SpeedMetricBox(
                    label = "UPLOAD",
                    value = result.uploadMbps?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                    unit = "Mbps",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SpeedMetricBox(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = unit,
                style = MonoSmallTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LiveActivityCard(events: List<ActivityEvent>) {
    val signalColors = LocalSignalColors.current
    val orderedEvents = remember(events) { events.asReversed() }
    val listState = rememberLazyListState()
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)

    LaunchedEffect(orderedEvents.lastOrNull()?.id, orderedEvents.size) {
        if (orderedEvents.isNotEmpty()) {
            listState.animateScrollToItem(orderedEvents.lastIndex)
        }
    }

    MinimalCard {
        if (orderedEvents.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timeline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "No activity yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 148.dp)
                    .drawWithContent {
                        drawContent()
                        val totalItems = listState.layoutInfo.totalItemsCount
                        val visibleItems = listState.layoutInfo.visibleItemsInfo
                        val isScrollable = listState.canScrollForward || listState.canScrollBackward ||
                            (totalItems > visibleItems.size && visibleItems.isNotEmpty())
                        if (isScrollable && totalItems > 0 && visibleItems.isNotEmpty()) {
                            val barWidth = 3.5.dp.toPx()
                            val verticalPad = 8.dp.toPx()
                            val rightMargin = 4.dp.toPx()
                            val trackHeight = (size.height - verticalPad * 2f).coerceAtLeast(1f)
                            val trackX = size.width - barWidth - rightMargin

                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(trackX, verticalPad),
                                size = Size(barWidth, trackHeight),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                            )

                            val avgItemHeight = (visibleItems.sumOf { it.size }.toFloat() / visibleItems.size)
                                .coerceAtLeast(1f)
                            val estimatedTotalHeight = (avgItemHeight * totalItems).coerceAtLeast(size.height)
                            val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat().coerceAtLeast(1f)
                            val thumbHeight = ((viewportHeight / estimatedTotalHeight) * trackHeight)
                                .coerceIn(20.dp.toPx().coerceAtMost(trackHeight), trackHeight)
                            val maxScroll = (estimatedTotalHeight - viewportHeight).coerceAtLeast(1f)
                            val currentScroll = (listState.firstVisibleItemIndex * avgItemHeight +
                                listState.firstVisibleItemScrollOffset).coerceIn(0f, maxScroll)
                            val thumbTop = verticalPad + (currentScroll / maxScroll) * (trackHeight - thumbHeight)

                            drawRoundRect(
                                color = thumbColor,
                                topLeft = Offset(trackX, thumbTop),
                                size = Size(barWidth, thumbHeight),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                            )
                        }
                    }
                    .testTag("live_activity_list"),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                itemsIndexed(
                    items = orderedEvents,
                    key = { _, event -> event.id },
                ) { index, event ->
                    val dotColor = when (event.level) {
                        ActivityLevel.SUCCESS -> signalColors.connected
                        ActivityLevel.WARNING -> signalColors.connecting
                        ActivityLevel.ERROR -> MaterialTheme.colorScheme.error
                        ActivityLevel.INFO -> MaterialTheme.colorScheme.tertiary
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (event.detail.isNotBlank()) {
                                Text(
                                    text = event.detail,
                                    style = MonoSmallTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = event.timestamp,
                            style = MonoSmallTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                    if (index < orderedEvents.lastIndex) {
                        HairlineDivider()
                    }
                }
            }
        }
    }
}

private fun formatRate(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1_048_576L -> String.format(Locale.US, "%.2f MB/s", bytesPerSec / 1_048_576.0)
        bytesPerSec >= 1_024L -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1_024.0)
        else -> "$bytesPerSec B/s"
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
        else -> "$bytes B"
    }
}
