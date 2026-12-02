package com.example

import com.example.domain.ChromeWebAppExporter
import com.example.ui.components.ScanPromptPreset
import com.example.ui.components.resolveScanPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanPromptTest {

    @Test
    fun `resolveScanPrompt uses custom question when provided and preset otherwise`() {
        assertEquals(
            "What is the total amount on this receipt?",
            resolveScanPrompt("  What is the total amount on this receipt?  ", ScanPromptPreset.AUTO_ANSWER)
        )
        assertEquals(
            ScanPromptPreset.SOLVE_PROBLEM.defaultPrompt,
            resolveScanPrompt("   ", ScanPromptPreset.SOLVE_PROBLEM)
        )
        assertEquals(
            ScanPromptPreset.READ_TEXT.defaultPrompt,
            resolveScanPrompt("", ScanPromptPreset.READ_TEXT)
        )
    }

    @Test
    fun `exported chrome web app includes scan button and capture input`() {
        val html = ChromeWebAppExporter.buildStandaloneIndexHtml(isBundledPwa = true)
        assertTrue(html.contains("id=\"scanBtn\""))
        assertTrue(html.contains("id=\"scanFileInput\""))
        assertTrue(html.contains("handleScanFile"))
    }
}
