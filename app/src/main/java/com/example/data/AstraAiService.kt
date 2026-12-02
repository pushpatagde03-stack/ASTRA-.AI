package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.domain.AstraPersonaCatalog
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

enum class AstraImageAspect(val label: String, val ratio: AspectRatio?) {
    SQUARE_DEFAULT("1:1 Square", null),
    PORTRAIT("3:4 Portrait", AspectRatio.PORTRAIT_3x4),
    LANDSCAPE("16:9 Wide", AspectRatio.LANDSCAPE_16x9)
}

class AstraAiService {

    private val fastModels: Map<String, GenerativeModel> by lazy {
        AstraPersonaCatalog.modes.associate { mode ->
            mode.id to createModel(modeId = mode.id, modelName = FAST_MODEL_NAME)
        }
    }

    private val standardModels: Map<String, GenerativeModel> by lazy {
        AstraPersonaCatalog.modes.associate { mode ->
            mode.id to createModel(modeId = mode.id, modelName = STANDARD_MODEL_NAME)
        }
    }

    private val imageModels: Map<AstraImageAspect, GenerativeModel> by lazy {
        AstraImageAspect.entries.associateWith { aspect ->
            createImageModel(aspect.ratio)
        }
    }

    private fun createModel(modeId: String, modelName: String): GenerativeModel {
        val persona = AstraPersonaCatalog.findMode(modeId)
        return Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(persona.systemPrompt) }
        )
    }

    private fun createImageModel(aspectRatio: AspectRatio?): GenerativeModel {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            if (aspectRatio != null) {
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspectRatio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config
        )
    }

    private fun modelFor(modeId: String, fastMode: Boolean): GenerativeModel {
        val resolvedId = AstraPersonaCatalog.findMode(modeId).id
        val pool = if (fastMode) fastModels else standardModels
        return pool[resolvedId] ?: pool.values.first()
    }

    fun streamReply(
        modeId: String,
        history: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap?,
        fastMode: Boolean = true
    ): Flow<String> {
        val model = modelFor(modeId, fastMode)
        val historyLimit = if (fastMode) 8 else 16
        val formattedHistory: List<Content> = history
            .takeLast(historyLimit)
            .filter { it.text.isNotBlank() }
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role) { text(msg.text) }
            }

        val promptContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(userPrompt)
        }

        return if (formattedHistory.isEmpty()) {
            model.generateContentStream(promptContent).mapNotNull { chunk -> chunk.text }
        } else {
            val chat = model.startChat(history = formattedHistory)
            chat.sendMessageStream(promptContent).mapNotNull { chunk -> chunk.text }
        }
    }

    suspend fun generateImage(
        prompt: String,
        referenceImage: Bitmap? = null,
        aspect: AstraImageAspect = AstraImageAspect.SQUARE_DEFAULT
    ): Bitmap? {
        val model = imageModels[aspect] ?: createImageModel(aspect.ratio)
        val response = if (referenceImage != null) {
            model.generateContent(
                content {
                    image(referenceImage)
                    text(prompt)
                }
            )
        } else {
            model.generateContent(prompt)
        }

        return response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
            ?.image
    }

    suspend fun saveChatImage(
        context: Context,
        messageId: String,
        bitmap: Bitmap
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.applicationContext.filesDir, CHAT_IMAGES_DIR).apply {
            if (!exists()) mkdirs()
        }
        val outFile = File(dir, "$messageId.png")
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        outFile
    }

    suspend fun exportChatImageToUri(
        context: Context,
        messageId: String,
        inMemoryBitmap: Bitmap?,
        destinationUri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val bitmapToSave = inMemoryBitmap ?: run {
                val file = chatImageFile(appCtx, messageId)
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            } ?: error("Generated image is no longer available.")

            appCtx.contentResolver.openOutputStream(destinationUri)?.use { out ->
                val ok = bitmapToSave.compress(Bitmap.CompressFormat.PNG, 100, out)
                if (!ok) error("Failed to encode PNG image.")
            } ?: error("Unable to open destination file.")
            "Saved image as PNG"
        }
    }

    suspend fun decodeScaledBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 896
    ): Bitmap? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val largestSide = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (largestSide / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val currentMax = max(decoded.width, decoded.height)
        if (currentMax <= maxDimension) {
            decoded
        } else {
            val scale = maxDimension.toFloat() / currentMax.toFloat()
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        }
    }

    companion object {
        const val FAST_MODEL_NAME = "gemini-3.5-flash-lite"
        const val STANDARD_MODEL_NAME = "gemini-3.8-flash"
        private const val CHAT_IMAGES_DIR = "astra_chat_images"

        private val slashCommandRegex = Regex(
            "^/(imagine|image|draw)\\s*(.*)$",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        private val naturalImageIntentRegex = Regex(
            "^(please\\s+)?(can you\\s+|could you\\s+|help me\\s+)?(generate|create|make|draw|paint|render|illustrate|design)\\s+(me\\s+)?(an?\\s+)?(image|picture|photo|artwork|illustration|drawing|sketch|painting|wallpaper|logo|poster|portrait)(\\b.*)?$",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        private val attachedEditIntentRegex = Regex(
            "^(please\\s+)?(can you\\s+|could you\\s+)?(edit|remix|restyle|transform|enhance|turn\\s+(this|it)\\s+into|change\\s+the\\s+(background|style|color|lighting|sky|outfit))(\\b.*)?$",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        fun detectChatImagePrompt(
            rawPrompt: String,
            explicitImageMode: Boolean,
            hasAttachedImage: Boolean = false
        ): String? {
            val trimmed = rawPrompt.trim()
            if (explicitImageMode) {
                return trimmed.ifBlank {
                    if (hasAttachedImage) {
                        "Enhance and artistically reimagine this image while keeping its main subject."
                    } else {
                        null
                    }
                }
            }
            if (trimmed.isBlank()) return null

            val slashMatch = slashCommandRegex.matchEntire(trimmed)
            if (slashMatch != null) {
                val body = slashMatch.groupValues[2].trim()
                return body.ifBlank {
                    if (hasAttachedImage) "Artistically reimagine this image." else null
                }
            }

            if (naturalImageIntentRegex.matches(trimmed)) {
                return trimmed
            }
            if (hasAttachedImage && attachedEditIntentRegex.matches(trimmed)) {
                return trimmed
            }
            return null
        }

        fun chatImageFile(context: Context, messageId: String): File {
            return File(File(context.applicationContext.filesDir, CHAT_IMAGES_DIR), "$messageId.png")
        }
    }
}
