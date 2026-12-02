package com.example

import com.example.data.AstraAiService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatImageIntentTest {

    @Test
    fun `explicit image mode accepts any prompt or attached photo`() {
        assertEquals(
            "Golden lotus floating in twilight sky",
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "Golden lotus floating in twilight sky",
                explicitImageMode = true
            )
        )
        assertEquals(
            "Enhance and artistically reimagine this image while keeping its main subject.",
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "",
                explicitImageMode = true,
                hasAttachedImage = true
            )
        )
        assertNull(
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "   ",
                explicitImageMode = true,
                hasAttachedImage = false
            )
        )
    }

    @Test
    fun `slash commands extract image prompt`() {
        assertEquals(
            "a futuristic observatory on Mars",
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "/imagine a futuristic observatory on Mars",
                explicitImageMode = false
            )
        )
        assertEquals(
            "serene Bodhi tree silhouette at dawn",
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "/draw serene Bodhi tree silhouette at dawn",
                explicitImageMode = false
            )
        )
    }

    @Test
    fun `natural image requests trigger generation while coding questions stay text chat`() {
        assertEquals(
            "Create an image of a golden Dharmachakra",
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "Create an image of a golden Dharmachakra",
                explicitImageMode = false
            )
        )
        assertEquals(
            "Please draw a portrait of a wise owl",
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "Please draw a portrait of a wise owl",
                explicitImageMode = false
            )
        )
        assertNull(
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "How do I draw a circle in Jetpack Compose Canvas?",
                explicitImageMode = false
            )
        )
        assertNull(
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "Create a Kotlin data class for User",
                explicitImageMode = false
            )
        )
    }

    @Test
    fun `attached photo edit instructions trigger image editing`() {
        assertEquals(
            "Edit this photo with warm sunset lighting",
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "Edit this photo with warm sunset lighting",
                explicitImageMode = false,
                hasAttachedImage = true
            )
        )
        assertNull(
            AstraAiService.detectChatImagePrompt(
                rawPrompt = "Edit this text for grammar",
                explicitImageMode = false,
                hasAttachedImage = false
            )
        )
    }
}
