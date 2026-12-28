package kittoku.osc.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import kittoku.osc.BuildConfig
import kittoku.osc.R
import kittoku.osc.data.APP_DISPLAY_VERSION
import kittoku.osc.data.CONTACT_EMAIL
import kittoku.osc.data.CONTACT_WEBSITE
import kittoku.osc.data.GITHUB_RELEASES_PAGE
import kittoku.osc.data.GITHUB_REPO
import kittoku.osc.data.GithubReleaseInfo
import kittoku.osc.data.UpdateCheckStatus
import kittoku.osc.ui.components.HairlineDivider
import kittoku.osc.ui.components.MinimalCard
import kittoku.osc.ui.components.SectionHeader
import kittoku.osc.ui.components.StatusBadge
import kittoku.osc.ui.components.TagChip
import kittoku.osc.ui.theme.LocalSignalColors
import kittoku.osc.ui.theme.MonoSmallTextStyle
import kittoku.osc.ui.theme.MonoTextStyle

@Composable
fun MenuInfoScreen(
    page: MenuPage,
    updateStatus: UpdateCheckStatus,
    onCheckForUpdates: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedArticle by remember(page) { mutableStateOf<HowToArticle?>(null) }

    BackHandler {
        if (selectedArticle != null) {
            selectedArticle = null
        } else {
            onBack()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (selectedArticle != null) selectedArticle = null else onBack()
                    },
                    modifier = Modifier.testTag("menu_info_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedArticle?.title ?: page.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                    )
                    Text(
                        text = if (selectedArticle != null) "Guide #${selectedArticle!!.number} · ${selectedArticle!!.readTime}" else page.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (page) {
                    MenuPage.PRIVACY_POLICY -> items(MenuContent.privacySections) { InfoSectionCard(it) }
                    MenuPage.TERMS -> items(MenuContent.termsSections) { InfoSectionCard(it) }
                    MenuPage.LIMITS -> items(MenuContent.limitsSections) { InfoSectionCard(it) }
                    MenuPage.FEATURES -> items(MenuContent.featuresSections) { InfoSectionCard(it) }
                    MenuPage.WARRANTIES -> items(MenuContent.warrantiesSections) { InfoSectionCard(it) }
                    MenuPage.ABOUT -> {
                        item { AboutHeroCard() }
                        items(MenuContent.aboutSections) { InfoSectionCard(it) }
                    }
                    MenuPage.FAQ -> items(MenuContent.faqItems) { FaqCard(it) }
                    MenuPage.HOW_TO -> {
                        val article = selectedArticle
                        if (article != null) {
                            item { HowToArticleReader(article) }
                        } else {
                            items(MenuContent.howToArticles, key = { it.number }) { item ->
                                HowToArticleRow(
                                    article = item,
                                    onClick = { selectedArticle = item },
                                )
                            }
                        }
                    }
                    MenuPage.CONTACT -> item { ContactContent() }
                    MenuPage.VERSION -> item {
                        VersionContent(
                            updateStatus = updateStatus,
                            onCheckForUpdates = onCheckForUpdates,
                        )
                    }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}

@Composable
private fun InfoSectionCard(section: InfoSection) {
    MinimalCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = section.heading,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = section.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (section.bullets.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    section.bullets.forEach { bullet ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 7.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary),
                            )
                            Text(
                                text = bullet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FaqCard(item: FaqItem) {
    var expanded by remember { mutableStateOf(false) }

    MinimalCard(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable { expanded = !expanded },
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.question,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Text(
                    text = item.answer,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun HowToArticleRow(
    article: HowToArticle,
    onClick: () -> Unit,
) {
    MinimalCard(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = article.number.toString().padStart(2, '0'),
                    style = MonoTextStyle,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = article.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TagChip(text = article.readTime)
        }
    }
}

@Composable
private fun HowToArticleReader(article: HowToArticle) {
    MinimalCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = article.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HairlineDivider(modifier = Modifier.padding(horizontal = 0.dp))
            article.steps.forEachIndexed { index, step ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MonoSmallTextStyle,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    Text(
                        text = step,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactContent() {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MinimalCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Get in Touch",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Questions about app features, bug reports, feedback, or general inquiries? Reach our team through the official channels below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        MinimalCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val intent = Intent(Intent.ACTION_VIEW, CONTACT_WEBSITE.toUri())
                        runCatching { context.startActivity(intent) }
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Website", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("gidor.co", style = MonoTextStyle, color = MaterialTheme.colorScheme.onSurface)
                }
                Icon(Icons.Rounded.OpenInNew, contentDescription = "Open gidor.co", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            HairlineDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val intent = Intent(Intent.ACTION_SENDTO, "mailto:$CONTACT_EMAIL".toUri())
                        runCatching { context.startActivity(intent) }
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Email,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Email", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(CONTACT_EMAIL, style = MonoTextStyle, color = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Email", CONTACT_EMAIL))
                        Toast.makeText(context, "Email copied", Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy email", modifier = Modifier.size(18.dp))
                }
            }
        }

        SectionHeader("General Support Info")
        InfoSectionCard(
            InfoSection(
                heading = "Helpful Details for Bug Reports",
                body = "When emailing info@gidor.co about a connection issue, including these details helps us diagnose it quickly:",
                bullets = listOf(
                    "App version (currently v$APP_DISPLAY_VERSION) and Android OS version",
                    "Selected server country and whether you are on Wi-Fi or mobile data",
                    "Exact error or status shown in the Live Activity feed",
                    "Please remove passwords before sharing exported profiles or logs",
                ),
            )
        )
    }
}

@Composable
private fun AboutHeroCard() {
    val signalColors = LocalSignalColors.current
    val isPreview = LocalInspectionMode.current
    MinimalCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AsyncImage(
                model = R.drawable.ic_gidor_logo,
                contentDescription = "Gidor logo",
                placeholder = if (isPreview) painterResource(R.drawable.ic_gidor_logo) else null,
                error = if (isPreview) painterResource(R.drawable.ic_gidor_logo) else null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp)),
            )
            Text(
                text = "Gidor",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            StatusBadge(
                label = "VERSION $APP_DISPLAY_VERSION (BUILD ${BuildConfig.VERSION_CODE})",
                color = signalColors.connected,
                containerColor = signalColors.connectedSurface,
            )
            Text(
                text = "Fast, private SSTP VPN client published by gidor.co",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun VersionContent(
    updateStatus: UpdateCheckStatus,
    onCheckForUpdates: () -> Unit,
) {
    val context = LocalContext.current
    val signalColors = LocalSignalColors.current

    val openHttpsUrl: (String) -> Unit = { url ->
        if (url.startsWith("https://")) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                .onFailure { Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show() }
        }
    }

    LaunchedEffect(Unit) {
        if (updateStatus is UpdateCheckStatus.Idle) {
            onCheckForUpdates()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MinimalCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 26.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }

                Text(
                    text = "v$APP_DISPLAY_VERSION",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Installed Build ${BuildConfig.VERSION_CODE} · Source: github.com/$GITHUB_REPO",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(4.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onCheckForUpdates,
                        enabled = updateStatus !is UpdateCheckStatus.Checking,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("check_update_button"),
                    ) {
                        if (updateStatus is UpdateCheckStatus.Checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Checking GitHub…")
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Check for Update")
                        }
                    }
                    OutlinedButton(
                        onClick = { openHttpsUrl(GITHUB_RELEASES_PAGE) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("open_github_releases_button"),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Releases")
                    }
                }
            }
        }

        when (updateStatus) {
            is UpdateCheckStatus.UpToDate -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = signalColors.connectedSurface,
                    border = BorderStroke(1.dp, signalColors.connected.copy(alpha = 0.3f)),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = signalColors.connected,
                        )
                        Column {
                            Text(
                                text = "You're up to date",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Installed v${updateStatus.currentVersion} matches latest GitHub release (v${updateStatus.latestVersion}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (updateStatus.recentReleases.isNotEmpty()) {
                    SectionHeader("Recent Release Changelogs")
                    updateStatus.recentReleases.take(5).forEach { release ->
                        ReleaseChangelogCard(
                            release = release,
                            isNewer = false,
                            onOpenRelease = { openHttpsUrl(release.htmlUrl) },
                        )
                    }
                }
            }

            is UpdateCheckStatus.UpdateAvailable -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = signalColors.connectingSurface,
                    border = BorderStroke(1.dp, signalColors.connecting.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = signalColors.connecting,
                            )
                            Column {
                                Text(
                                    text = "New version available: v${updateStatus.latestVersion}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Installed: v${updateStatus.currentVersion} → Latest: v${updateStatus.latestVersion}",
                                    style = MonoSmallTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val apkUrl = updateStatus.latestRelease?.apkDownloadUrl
                            if (!apkUrl.isNullOrBlank()) {
                                Button(
                                    onClick = { openHttpsUrl(apkUrl) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("download_update_apk_button"),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Download APK")
                                }
                            }
                            OutlinedButton(
                                onClick = { openHttpsUrl(updateStatus.url) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("go_to_release_page_button"),
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Go to Release")
                            }
                        }
                        Text(
                            text = "Opens the signed release asset securely in your browser without requiring sensitive app-install permissions.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val listToShow = updateStatus.newerReleases.ifEmpty { updateStatus.recentReleases }
                if (listToShow.isNotEmpty()) {
                    SectionHeader(
                        if (updateStatus.newerReleases.isNotEmpty()) "What's New (${updateStatus.newerReleases.size})"
                        else "Release Changelogs"
                    )
                    listToShow.forEach { release ->
                        ReleaseChangelogCard(
                            release = release,
                            isNewer = updateStatus.newerReleases.any { it.tagName == release.tagName },
                            onOpenRelease = { openHttpsUrl(release.htmlUrl) },
                        )
                    }
                }
            }

            is UpdateCheckStatus.Error -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = updateStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        OutlinedButton(
                            onClick = { openHttpsUrl(GITHUB_RELEASES_PAGE) },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open GitHub Releases")
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}

@Composable
private fun ReleaseChangelogCard(
    release: GithubReleaseInfo,
    isNewer: Boolean,
    onOpenRelease: () -> Unit,
) {
    val signalColors = LocalSignalColors.current
    MinimalCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = release.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (release.publishedAt.isNotBlank()) {
                        Text(
                            text = "${release.tagName} · ${release.publishedAt}",
                            style = MonoSmallTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (isNewer) {
                    StatusBadge(
                        label = "NEW",
                        color = signalColors.connecting,
                        containerColor = signalColors.connectingSurface,
                    )
                }
            }
            HairlineDivider(modifier = Modifier.padding(horizontal = 0.dp))
            Text(
                text = release.changelog,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onOpenRelease,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.align(Alignment.End),
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Release Page")
            }
        }
    }
}
