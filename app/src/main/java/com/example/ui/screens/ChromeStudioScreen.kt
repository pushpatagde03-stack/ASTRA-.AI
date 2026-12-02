package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AstraSessionDataStore
import com.example.domain.AstraPersonaCatalog
import com.example.domain.ChromeSeoShowcaseBuilder
import com.example.domain.ChromeWebAppExporter
import com.example.domain.ChromeWebsiteConfig
import com.example.ui.components.GoogleSearchPreviewCard
import com.example.ui.components.HostingAndIndexingWizardCard
import com.example.ui.components.WebsiteSeoSetupCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ChromeStudioScreen(
    selectedModeId: String,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionStore = remember(context) { AstraSessionDataStore(context.applicationContext) }
    val activeMode = remember(selectedModeId) { AstraPersonaCatalog.findMode(selectedModeId) }

    var websiteConfig by remember { mutableStateOf(ChromeWebsiteConfig()) }
    var hasLoadedStoredConfig by remember { mutableStateOf(false) }

    LaunchedEffect(sessionStore) {
        sessionStore.observeChromeWebsiteConfig().collect { stored ->
            if (!hasLoadedStoredConfig) {
                websiteConfig = stored
                hasLoadedStoredConfig = true
            }
        }
    }

    LaunchedEffect(websiteConfig, hasLoadedStoredConfig) {
        if (!hasLoadedStoredConfig) return@LaunchedEffect
        delay(350)
        withContext(Dispatchers.IO) {
            runCatching { sessionStore.saveChromeWebsiteConfig(websiteConfig) }
        }
    }

    val showcaseHtml by produceState(initialValue = "", websiteConfig) {
        value = withContext(Dispatchers.Default) {
            ChromeSeoShowcaseBuilder.buildShowcaseIndexHtml(websiteConfig, isBundledPwa = false)
        }
    }
    val webAppHtml by produceState(initialValue = "", websiteConfig) {
        value = withContext(Dispatchers.Default) {
            ChromeWebAppExporter.buildStandaloneIndexHtml(
                isBundledPwa = false,
                config = websiteConfig,
                showShowcaseBackLink = false
            )
        }
    }
    val sitemapXml by produceState(initialValue = "", websiteConfig) {
        value = withContext(Dispatchers.Default) {
            ChromeSeoShowcaseBuilder.buildSitemapXml(websiteConfig)
        }
    }
    val robotsTxt by produceState(initialValue = "", websiteConfig) {
        value = withContext(Dispatchers.Default) {
            ChromeSeoShowcaseBuilder.buildRobotsTxt(websiteConfig)
        }
    }
    val markdownBlueprint by produceState(initialValue = "") {
        value = withContext(Dispatchers.Default) { AstraPersonaCatalog.buildMarkdownBlueprint() }
    }
    val jsonBlueprint by produceState(initialValue = "") {
        value = withContext(Dispatchers.Default) { AstraPersonaCatalog.buildJsonBlueprint() }
    }

    var previewTab by remember { mutableStateOf("showcase") }

    val saveSeoZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val msg = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ChromeWebAppExporter.writeSeoWebsiteZip(out, websiteConfig)
                        } ?: error("Unable to open destination file.")
                        "Exported Astra AI SEO Website (.zip)! Unzip and upload to Netlify Drop or GitHub Pages, then submit sitemap.xml in Search Console."
                    }.getOrElse { e ->
                        e.localizedMessage ?: "Failed to export SEO website bundle."
                    }
                }
                onShowMessage(msg)
            }
        }
    }

    val saveHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val msg = withContext(Dispatchers.IO) {
                    runCatching {
                        val content = showcaseHtml.ifEmpty {
                            ChromeSeoShowcaseBuilder.buildShowcaseIndexHtml(
                                config = websiteConfig,
                                isBundledPwa = false
                            )
                        }
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        } ?: error("Unable to open destination file.")
                        "Saved Showcase index.html! Upload to any web host or open directly in Google Chrome."
                    }.getOrElse { e ->
                        e.localizedMessage ?: "Failed to save showcase HTML file."
                    }
                }
                onShowMessage(msg)
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.studio_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.studio_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                GoogleSearchPreviewCard(config = websiteConfig)
            }

            item {
                WebsiteSeoSetupCard(
                    config = websiteConfig,
                    onConfigChange = { updated -> websiteConfig = updated },
                    onCopyGscMeta = {
                        val token = websiteConfig.verificationToken
                        if (token.isNotBlank()) {
                            val tag = """<meta name="google-site-verification" content="$token" />"""
                            copyToClipboard(context, "Google Search Console Verification Tag", tag)
                            onShowMessage("Copied <meta name=\"google-site-verification\"> tag.")
                        }
                    }
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            MaterialTheme.shapes.large
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Export Searchable Chrome Website",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Packages index.html (App Showcase with APK & Chrome Install links), app.html (Live AI Workspace), sitemap.xml, robots.txt, manifest.webmanifest, sw.js & icon.svg.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { saveSeoZipLauncher.launch("astra-ai-seo-website.zip") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("export_seo_website_zip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderZip,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(stringResource(R.string.export_seo_bundle))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { saveHtmlLauncher.launch("index.html") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_chrome_html_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(stringResource(R.string.save_showcase_html))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, "Astra AI System Prompt", activeMode.systemPrompt)
                                    onShowMessage("Copied ${activeMode.name} system prompt.")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_prompt_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text("Copy Prompt")
                            }
                            OutlinedButton(
                                onClick = {
                                    val fullHtml = showcaseHtml.ifEmpty {
                                        ChromeSeoShowcaseBuilder.buildShowcaseIndexHtml(
                                            config = websiteConfig,
                                            isBundledPwa = false
                                        )
                                    }
                                    shareText(context, "Astra AI Showcase Website HTML", fullHtml)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_html_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text("Share HTML")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val md = markdownBlueprint.ifEmpty { AstraPersonaCatalog.buildMarkdownBlueprint() }
                                    copyToClipboard(context, "Astra AI Markdown Blueprint", md)
                                    onShowMessage("Copied full Markdown persona blueprint.")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_markdown_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text("Copy Markdown")
                            }
                            OutlinedButton(
                                onClick = {
                                    val js = jsonBlueprint.ifEmpty { AstraPersonaCatalog.buildJsonBlueprint() }
                                    copyToClipboard(context, "Astra AI JSON Blueprint", js)
                                    onShowMessage("Copied JSON blueprint.")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_json_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Code,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text("Copy JSON")
                            }
                        }
                    }
                }
            }

            item {
                HostingAndIndexingWizardCard(
                    config = websiteConfig,
                    onExportSeoBundle = { saveSeoZipLauncher.launch("astra-ai-seo-website.zip") },
                    onOpenUrl = { url ->
                        openExternalBrowser(context, url, onShowMessage)
                    },
                    onCopySitemapUrl = {
                        val sitemapUrl = if (websiteConfig.normalizedSiteUrl.isNotBlank()) {
                            "${websiteConfig.normalizedSiteUrl}/sitemap.xml"
                        } else {
                            "https://your-site.netlify.app/sitemap.xml"
                        }
                        copyToClipboard(context, "Sitemap URL", sitemapUrl)
                        onShowMessage("Copied $sitemapUrl")
                    }
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            MaterialTheme.shapes.large
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Core Identity & Tone Pillars",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = AstraPersonaCatalog.CORE_ARCHETYPE,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        AstraPersonaCatalog.tonePillars.forEach { (title, desc) ->
                            Text(
                                text = "• $title: $desc",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            MaterialTheme.shapes.large
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "showcase" to "Showcase HTML",
                                "sitemap" to "sitemap.xml",
                                "robots" to "robots.txt",
                                "webapp" to "Web App HTML",
                                "prompt" to "System Prompt",
                                "json" to "JSON Spec"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = previewTab == key,
                                    onClick = { previewTab = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        val (previewHeading, rawPreview) = when (previewTab) {
                            "sitemap" -> "sitemap.xml Preview" to sitemapXml.ifEmpty { "Preparing sitemap.xml…" }
                            "robots" -> "robots.txt Preview" to robotsTxt.ifEmpty { "Preparing robots.txt…" }
                            "webapp" -> "Chrome Web App (app.html) Preview" to webAppHtml.ifEmpty { "Preparing Web App HTML…" }
                            "json" -> "JSON Blueprint Preview" to jsonBlueprint.ifEmpty { "Preparing JSON preview…" }
                            "prompt" -> "Active System Prompt (${activeMode.name})" to activeMode.systemPrompt
                            else -> "Showcase Homepage (index.html) Preview" to showcaseHtml.ifEmpty { "Preparing Showcase HTML…" }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = previewHeading,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, previewHeading, rawPreview)
                                    onShowMessage("Copied $previewHeading")
                                },
                                modifier = Modifier.testTag("copy_inspector_preview_button")
                            ) {
                                Text("Copy")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val previewDisplay = remember(rawPreview) {
                            if (rawPreview.length > 2_400) {
                                rawPreview.take(2_400) + "\n\n… (preview truncated for smooth scrolling — full file is exported/copied)"
                            } else {
                                rawPreview
                            }
                        }
                        SelectionContainer {
                            Text(
                                text = previewDisplay,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareText(context: Context, subject: String, content: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, content)
    }
    context.startActivity(Intent.createChooser(sendIntent, subject))
}

private fun openExternalBrowser(
    context: Context,
    url: String,
    onShowMessage: (String) -> Unit
) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }.onFailure {
        onShowMessage("Open this URL in Chrome: $url")
    }
}
