package kittoku.osc.ui.components

import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mndiad.android.sdk.Mnd
import com.mndiad.android.sdk.banners.BannerCallbacks
import com.mndiad.android.sdk.banners.BannerPosition
import com.mndiad.android.sdk.banners.BannerSize
import com.mndiad.android.sdk.banners.BannerView
import kittoku.osc.BuildConfig
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

const val MONDIAD_HOME_BANNER_ZONE_ID = "8e77c4a2-1fed-4df7-a33f-48f0d6a33d75"
private const val TAG = "MondiadBanner"
private const val ERROR_NO_FILL_CODE = "ff5d6133-f706-4527-94d8-6e2ae8a75dec"
private const val ERROR_REQUEST_FAILED_CODE = "90c21ed5-2105-4531-a5f0-323aa93fa815"

private enum class BannerLoadState {
    LOADING,
    SHOWN,
    FAILED,
}

@Composable
fun MondiadHomeBanner(
    zoneId: String = MONDIAD_HOME_BANNER_ZONE_ID,
    modifier: Modifier = Modifier,
) {
    val isPreview = LocalInspectionMode.current
    var loadState by remember(zoneId) { mutableStateOf(BannerLoadState.LOADING) }
    var errorMessage by remember(zoneId) { mutableStateOf<String?>(null) }
    var reloadKey by remember(zoneId) { mutableIntStateOf(0) }
    var autoRetried by remember(zoneId) { mutableStateOf(false) }

    // One automatic retry on transient initial failure
    LaunchedEffect(loadState, autoRetried) {
        if (loadState == BannerLoadState.FAILED && !autoRetried) {
            autoRetried = true
            delay(4000L)
            errorMessage = null
            loadState = BannerLoadState.LOADING
            reloadKey += 1
        }
    }

    val bannerWidthDp = BannerSize.SMARTPHONE_BANNER.width.dp
    val bannerHeightDp = BannerSize.SMARTPHONE_BANNER.height.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("home_banner_ad"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        if (isPreview) {
            Box(
                modifier = Modifier
                    .width(bannerWidthDp)
                    .height(bannerHeightDp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Banner Ad",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = bannerHeightDp)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (loadState == BannerLoadState.FAILED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = errorMessage ?: "Ad unavailable",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                errorMessage = null
                                loadState = BannerLoadState.LOADING
                                reloadKey += 1
                            },
                            modifier = Modifier.testTag("retry_banner_ad_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Retry loading ad",
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                } else {
                    key(zoneId, reloadKey) {
                        AndroidView(
                            modifier = Modifier
                                .width(bannerWidthDp)
                                .height(bannerHeightDp),
                            factory = { ctx ->
                                if (BuildConfig.DEBUG) {
                                    // Enable Mondiad SDK Logcat diagnostics (tag: "Mnd") before first BannerView init
                                    Mnd.banners.logLevel = Log.DEBUG
                                }
                                // Demo mode enabled briefly to verify the 320x50 banner layout
                                Mnd.banners.demoMode = true
                                Log.d(TAG, "Initializing BannerView in demo mode for zone $zoneId")
                                val density = ctx.resources.displayMetrics.density
                                BannerView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        (BannerSize.SMARTPHONE_BANNER.width * density).roundToInt(),
                                        (BannerSize.SMARTPHONE_BANNER.height * density).roundToInt(),
                                    )
                                    this.zoneId = zoneId
                                    this.position = BannerPosition.VIEW
                                    this.size = BannerSize.SMARTPHONE_BANNER
                                    this.applySafeOffset = true
                                    this.bannerCallbacks = object : BannerCallbacks {
                                        override fun onAdShown() {
                                            Log.d(TAG, "Banner ad shown for zone $zoneId")
                                            post {
                                                errorMessage = null
                                                loadState = BannerLoadState.SHOWN
                                            }
                                        }

                                        override fun onAdFailedToLoad(error: String) {
                                            val readable = formatMondiadError(error)
                                            Log.w(TAG, "Banner ad failed to load ($error): $readable")
                                            post {
                                                errorMessage = readable
                                                loadState = BannerLoadState.FAILED
                                            }
                                        }
                                    }
                                    start()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun formatMondiadError(rawError: String): String = when {
    rawError.contains(ERROR_NO_FILL_CODE) -> "No ad available for this zone right now"
    rawError.contains(ERROR_REQUEST_FAILED_CODE) -> "Ad request failed (check connection)"
    rawError.isBlank() -> "Ad unavailable"
    else -> rawError
}
