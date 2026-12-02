package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.ChromeWebsiteConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoogleSearchPreviewCard(
    config: ChromeWebsiteConfig,
    modifier: Modifier = Modifier
) {
    val hasUrl = config.normalizedSiteUrl.isNotBlank()
    val hasToken = config.verificationToken.isNotBlank()
    val hasApk = config.normalizedApkUrl.isNotBlank()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                shape = MaterialTheme.shapes.large
            )
            .testTag("google_search_preview_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Live Google Search Preview",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.medium
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Astra AI",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasUrl) config.normalizedSiteUrl else "https://your-site.netlify.app",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = config.siteTitle.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_TITLE },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = config.siteDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadgeChip(
                    label = if (hasUrl) "Canonical URL Ready" else "Using Default Preview URL",
                    isReady = hasUrl
                )
                StatusBadgeChip(
                    label = if (hasToken) "GSC Tag Embedded" else "GSC Tag Optional",
                    isReady = hasToken
                )
                StatusBadgeChip(
                    label = if (hasApk) "APK Link Linked" else "Chrome Install Ready",
                    isReady = true
                )
            }
        }
    }
}

@Composable
private fun StatusBadgeChip(
    label: String,
    isReady: Boolean
) {
    Surface(
        shape = CircleShape,
        color = if (isReady) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier.border(
            width = 1.dp,
            color = if (isReady) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            shape = CircleShape
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isReady) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun WebsiteSeoSetupCard(
    config: ChromeWebsiteConfig,
    onConfigChange: (ChromeWebsiteConfig) -> Unit,
    onCopyGscMeta: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showUrlWarning = config.siteUrl.isNotBlank() && config.normalizedSiteUrl.isBlank()
    val extractedToken = config.verificationToken

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                MaterialTheme.shapes.large
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.seo_setup_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "These settings are saved automatically and embedded into your exported index.html, app.html, sitemap.xml, and robots.txt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = config.siteUrl,
                onValueChange = { onConfigChange(config.copy(siteUrl = it)) },
                label = { Text(stringResource(R.string.seo_site_url_label)) },
                placeholder = { Text(stringResource(R.string.seo_site_url_hint)) },
                singleLine = true,
                isError = showUrlWarning,
                supportingText = {
                    Text(
                        if (showUrlWarning) {
                            "Enter a valid web domain such as https://astra-ai.netlify.app"
                        } else {
                            "Used for canonical URL, sitemap.xml & robots.txt"
                        }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("website_url_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = config.googleSiteVerification,
                onValueChange = { onConfigChange(config.copy(googleSiteVerification = it)) },
                label = { Text(stringResource(R.string.seo_gsc_label)) },
                placeholder = { Text(stringResource(R.string.seo_gsc_hint)) },
                singleLine = true,
                supportingText = {
                    Text(
                        if (extractedToken.isNotBlank()) {
                            "Active token: $extractedToken"
                        } else {
                            "Accepts either a plain token or the full Google Search Console <meta> tag"
                        }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gsc_verification_input")
            )

            AnimatedVisibility(visible = extractedToken.isNotBlank()) {
                TextButton(
                    onClick = onCopyGscMeta,
                    modifier = Modifier.testTag("copy_gsc_meta_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                    Text("Copy Verification <meta> Tag")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = config.apkDownloadUrl,
                onValueChange = { onConfigChange(config.copy(apkDownloadUrl = it)) },
                label = { Text(stringResource(R.string.seo_apk_label)) },
                placeholder = { Text(stringResource(R.string.seo_apk_hint)) },
                singleLine = true,
                supportingText = {
                    Text("When set, your showcase homepage shows a direct Download Android APK button.")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apk_download_url_input")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostingAndIndexingWizardCard(
    config: ChromeWebsiteConfig,
    onExportSeoBundle: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopySitemapUrl: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sitemapUrl = if (config.normalizedSiteUrl.isNotBlank()) {
        "${config.normalizedSiteUrl}/sitemap.xml"
    } else {
        "https://your-site.netlify.app/sitemap.xml"
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                MaterialTheme.shapes.large
            )
            .testTag("hosting_wizard_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RocketLaunch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.wizard_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            WizardStepRow(
                stepNumber = "1",
                title = "Export the SEO Website Bundle (.zip)",
                detail = "Includes Showcase index.html (with APK & Chrome install buttons), app.html, sitemap.xml, robots.txt, manifest.webmanifest & sw.js."
            )
            WizardStepRow(
                stepNumber = "2",
                title = "Publish unzipped folder on free HTTPS hosting",
                detail = "Drag the unzipped folder onto Netlify Drop or push it to GitHub Pages so anyone in Google Chrome can open it."
            )
            WizardStepRow(
                stepNumber = "3",
                title = "Verify ownership in Google Search Console",
                detail = "Paste your live URL above, copy your HTML verification tag token from Search Console, paste it above, and re-export if needed."
            )
            WizardStepRow(
                stepNumber = "4",
                title = "Submit sitemap.xml to appear in search",
                detail = "Submit $sitemapUrl inside Search Console -> Sitemaps so Google indexes Astra AI by Samyak Ashwin Shende."
            )

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = onExportSeoBundle,
                    label = { Text("1. Export Bundle") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wizard_export_chip")
                )
                AssistChip(
                    onClick = { onOpenUrl("https://app.netlify.com/drop") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("2. Netlify Drop") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_netlify_drop_chip")
                )
                AssistChip(
                    onClick = { onOpenUrl("https://pages.github.com/") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("GitHub Pages") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_github_pages_chip")
                )
                AssistChip(
                    onClick = { onOpenUrl("https://search.google.com/search-console/welcome") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("3. Search Console") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_search_console_chip")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onCopySitemapUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("copy_sitemap_url_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text("Copy Sitemap URL ($sitemapUrl)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun WizardStepRow(
    stepNumber: String,
    title: String,
    detail: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stepNumber,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
