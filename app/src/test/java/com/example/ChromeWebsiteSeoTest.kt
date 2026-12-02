package com.example

import com.example.domain.ChromeSeoShowcaseBuilder
import com.example.domain.ChromeWebAppExporter
import com.example.domain.ChromeWebsiteConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ChromeWebsiteSeoTest {

    @Test
    fun `extractVerificationToken handles plain tokens, full meta tags, and strips unsafe chars`() {
        assertEquals(
            "abc123_XYZ-99",
            ChromeWebsiteConfig.extractVerificationToken("  abc123_XYZ-99  ")
        )
        assertEquals(
            "gscToken456",
            ChromeWebsiteConfig.extractVerificationToken(
                """<meta name="google-site-verification" content="gscToken456" />"""
            )
        )
        assertEquals(
            "singleQuoted789",
            ChromeWebsiteConfig.extractVerificationToken(
                """<meta name='google-site-verification' content='singleQuoted789'>"""
            )
        )
        assertEquals(
            "clean123",
            ChromeWebsiteConfig.extractVerificationToken("clean<123>\"")
        )
    }

    @Test
    fun `normalizeBaseUrl adds https scheme, removes trailing slashes, and rejects invalid hosts`() {
        assertEquals(
            "https://astra-ai.netlify.app",
            ChromeWebsiteConfig.normalizeBaseUrl("astra-ai.netlify.app/index.html")
        )
        assertEquals(
            "https://samyak.github.io/astra",
            ChromeWebsiteConfig.normalizeBaseUrl("https://samyak.github.io/astra/")
        )
        assertEquals("", ChromeWebsiteConfig.normalizeBaseUrl("   "))
        assertEquals("", ChromeWebsiteConfig.normalizeBaseUrl("localhost_no_dot"))
    }

    @Test
    fun `showcase html embeds SEO tags, verification token, JSON-LD, and conditional APK link`() {
        val config = ChromeWebsiteConfig(
            siteUrl = "astra-samyak.netlify.app",
            googleSiteVerification = """<meta name="google-site-verification" content="verify-me-777" />""",
            apkDownloadUrl = "https://github.com/samyak/astra/releases/latest/download/astra.apk"
        )
        val html = ChromeSeoShowcaseBuilder.buildShowcaseIndexHtml(config, isBundledPwa = true)

        assertTrue(html.contains("<title>Astra AI by Samyak Ashwin Shende</title>"))
        assertTrue(html.contains("""<meta name="google-site-verification" content="verify-me-777" />"""))
        assertTrue(html.contains("""<link rel="canonical" href="https://astra-samyak.netlify.app/" />"""))
        assertTrue(html.contains(""""@type": "SoftwareApplication""""))
        assertTrue(html.contains(""""@type": "FAQPage""""))
        assertTrue(html.contains("https://github.com/samyak/astra/releases/latest/download/astra.apk"))
        assertTrue(html.contains("Download Android APK"))
        assertTrue(html.contains("""href="./app.html""""))

        val noApkHtml = ChromeSeoShowcaseBuilder.buildShowcaseIndexHtml(
            ChromeWebsiteConfig(siteUrl = "https://astra-samyak.netlify.app"),
            isBundledPwa = true
        )
        assertFalse(noApkHtml.contains("apkDownloadBtn"))
        assertTrue(noApkHtml.contains("apkInfoBtn"))
    }

    @Test
    fun `seo website zip contains all 8 files including sitemap, robots, showcase, and app`() {
        val config = ChromeWebsiteConfig(
            siteUrl = "https://astra-web.netlify.app",
            googleSiteVerification = "token_abc_123"
        )
        val out = ByteArrayOutputStream()
        ChromeWebAppExporter.writeSeoWebsiteZip(out, config)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val expectedFiles = listOf(
            "index.html",
            "app.html",
            "sitemap.xml",
            "robots.txt",
            "manifest.webmanifest",
            "sw.js",
            "icon.svg",
            "README.txt"
        )
        expectedFiles.forEach { fileName ->
            assertTrue("Missing ZIP entry $fileName", entries.containsKey(fileName))
        }

        val sitemap = entries.getValue("sitemap.xml")
        assertTrue(sitemap.contains("<loc>https://astra-web.netlify.app/</loc>"))
        assertTrue(sitemap.contains("<loc>https://astra-web.netlify.app/app.html</loc>"))

        val robots = entries.getValue("robots.txt")
        assertTrue(robots.contains("Allow: /"))
        assertTrue(robots.contains("Sitemap: https://astra-web.netlify.app/sitemap.xml"))

        val appHtml = entries.getValue("app.html")
        assertTrue(appHtml.contains("Astra AI by Samyak Ashwin Shende"))
        assertTrue(appHtml.contains("""href="./index.html""""))
        assertTrue(appHtml.contains("id=\"scanBtn\""))
        assertTrue(appHtml.contains("gemini-3.5-flash-lite"))
    }
}
