package com.example

import com.example.domain.ChromeWebAppExporter
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ChromeWebAppExporterTest {

    @Test
    fun `chrome pwa zip contains all installable web app files and owner attribution`() {
        val out = ByteArrayOutputStream()
        ChromeWebAppExporter.writeChromePwaZip(out)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        assertTrue(entries.containsKey("index.html"))
        assertTrue(entries.containsKey("manifest.webmanifest"))
        assertTrue(entries.containsKey("sw.js"))
        assertTrue(entries.containsKey("icon.svg"))
        assertTrue(entries.containsKey("README.txt"))

        val html = entries.getValue("index.html")
        assertTrue(html.contains("Samyak Ashwin Shende"))
        assertTrue(html.contains("gemini-3.5-flash-lite"))
        assertTrue(html.contains("gemini-nano-banana-2.1"))
        assertTrue(html.contains("manifest.webmanifest"))

        val manifest = entries.getValue("manifest.webmanifest")
        assertTrue(manifest.contains("Astra AI"))
        assertTrue(manifest.contains("standalone"))
    }
}
