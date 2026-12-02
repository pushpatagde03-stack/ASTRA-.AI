package com.example

import com.example.domain.ChromeWebAppExporter
import com.example.ui.components.mergeDictationTranscript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechToTextMergeTest {

    @Test
    fun `mergeDictationTranscript handles empty and existing prompt text`() {
        assertEquals("explain quantum physics", mergeDictationTranscript("", "  explain quantum physics  "))
        assertEquals("Explain quantum physics", mergeDictationTranscript("Explain", "quantum physics"))
        assertEquals("Explain quantum physics", mergeDictationTranscript("Explain ", "quantum physics"))
        assertEquals("Draft prompt", mergeDictationTranscript("Draft prompt", "   "))
    }

    @Test
    fun `exported chrome web app includes microphone voice input button`() {
        val html = ChromeWebAppExporter.buildStandaloneIndexHtml(isBundledPwa = true)
        assertTrue(html.contains("id=\"micBtn\""))
        assertTrue(html.contains("SpeechRecognition"))
    }
}
