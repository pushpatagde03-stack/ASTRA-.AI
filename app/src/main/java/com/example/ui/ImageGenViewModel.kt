package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AstraAiService
import com.example.data.AstraImageAspect
import com.google.firebase.ai.type.QuotaExceededException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data class Loading(val prompt: String) : ImageGenUiState
    data class Success(
        val bitmap: Bitmap,
        val prompt: String,
        val aspectLabel: String,
        val durationSeconds: Double = 0.0
    ) : ImageGenUiState
    data class Error(
        val message: String,
        val prompt: String
    ) : ImageGenUiState
}

data class ImagePromptPreset(
    val title: String,
    val prompt: String,
    val aspect: AstraImageAspect = AstraImageAspect.SQUARE_DEFAULT
)

object ImagePromptPresets {
    val presets: List<ImagePromptPreset> = listOf(
        ImagePromptPreset(
            title = "Golden Dharmachakra",
            prompt = "A luminous golden eight-spoked Dharmachakra floating above a serene lotus pond under a twilight indigo sky, subtle cyan bioluminescent mist, clean minimalist sacred geometry artwork",
            aspect = AstraImageAspect.SQUARE_DEFAULT
        ),
        ImagePromptPreset(
            title = "Cosmic Observatory",
            prompt = "A sleek futuristic glass observatory perched on a misty mountain ridge looking out at a deep indigo nebula and starlight, architectural photography, crisp cyan rim lighting",
            aspect = AstraImageAspect.LANDSCAPE
        ),
        ImagePromptPreset(
            title = "Zen Desk Setup",
            prompt = "Minimalist warm wood creative workstation beside a tall window overlooking calm pine trees, soft morning sunlight, ceramic tea cup, editorial product photography",
            aspect = AstraImageAspect.PORTRAIT
        ),
        ImagePromptPreset(
            title = "Bodhi Leaf Emblem",
            prompt = "Intricate glowing cyan and warm gold Bodhi leaf illustration crafted in fine stained glass and brushed brass lines on a deep obsidian backdrop, centered composition",
            aspect = AstraImageAspect.SQUARE_DEFAULT
        )
    )
}

class ImageGenViewModel(
    private val aiService: AstraAiService
) : ViewModel() {

    private val _uiState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val uiState: StateFlow<ImageGenUiState> = _uiState.asStateFlow()

    private val _promptText = MutableStateFlow("")
    val promptText: StateFlow<String> = _promptText.asStateFlow()

    private val _selectedAspect = MutableStateFlow(AstraImageAspect.SQUARE_DEFAULT)
    val selectedAspect: StateFlow<AstraImageAspect> = _selectedAspect.asStateFlow()

    private val _referenceImageUri = MutableStateFlow<Uri?>(null)
    val referenceImageUri: StateFlow<Uri?> = _referenceImageUri.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private var activeJob: Job? = null

    fun updatePrompt(text: String) {
        _promptText.value = text
    }

    fun selectAspect(aspect: AstraImageAspect) {
        _selectedAspect.value = aspect
    }

    fun attachReferenceImage(uri: Uri?) {
        _referenceImageUri.value = uri
    }

    fun applyPreset(preset: ImagePromptPreset) {
        _promptText.value = preset.prompt
        _selectedAspect.value = preset.aspect
    }

    fun dismissError() {
        if (_uiState.value is ImageGenUiState.Error) {
            _uiState.value = ImageGenUiState.Idle
        }
    }

    fun generateImage(context: Context) {
        val cleanPrompt = _promptText.value.trim()
        val refUri = _referenceImageUri.value
        val effectivePrompt = when {
            cleanPrompt.isNotBlank() -> cleanPrompt
            refUri != null -> "Enhance the lighting, clarity, and artistic atmosphere of this image while preserving its main subject."
            else -> return
        }
        if (_uiState.value is ImageGenUiState.Loading) return

        val aspect = _selectedAspect.value
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = ImageGenUiState.Loading(effectivePrompt)
            try {
                val startNs = System.nanoTime()
                val referenceBitmap = refUri?.let { uri ->
                    aiService.decodeScaledBitmap(
                        context = context.applicationContext,
                        uri = uri,
                        maxDimension = 768
                    )
                }
                val generated = withTimeout(60_000L) {
                    aiService.generateImage(
                        prompt = effectivePrompt,
                        referenceImage = referenceBitmap,
                        aspect = aspect
                    )
                }
                val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0)
                    .coerceAtLeast(0.1)
                if (generated != null) {
                    _uiState.value = ImageGenUiState.Success(
                        bitmap = generated,
                        prompt = effectivePrompt,
                        aspectLabel = aspect.label,
                        durationSeconds = elapsedSec
                    )
                } else {
                    _uiState.value = ImageGenUiState.Error(
                        message = "The model completed without returning an image. Try refining your prompt.",
                        prompt = effectivePrompt
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _uiState.value = ImageGenUiState.Error(
                    message = "Image generation timed out after 60 seconds. Please try again.",
                    prompt = effectivePrompt
                )
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Image generation quota exceeded", e)
                _uiState.value = ImageGenUiState.Error(
                    message = "Image generation quota exceeded. Verify your Firebase project is on the Blaze plan or try again shortly.",
                    prompt = effectivePrompt
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _uiState.value = ImageGenUiState.Error(
                    message = e.localizedMessage ?: "Image generation failed.",
                    prompt = effectivePrompt
                )
            }
        }
    }

    fun useCurrentImageForEdit(context: Context) {
        val currentSuccess = _uiState.value as? ImageGenUiState.Success ?: return
        viewModelScope.launch {
            val cachedUri = withContext(Dispatchers.IO) {
                runCatching {
                    val file = java.io.File(
                        context.applicationContext.cacheDir,
                        "astra_edit_ref_${System.currentTimeMillis()}.png"
                    )
                    java.io.FileOutputStream(file).use { out ->
                        currentSuccess.bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
                    }
                    Uri.fromFile(file)
                }.getOrNull()
            }
            if (cachedUri != null) {
                _referenceImageUri.value = cachedUri
                _promptText.value = ""
            }
        }
    }

    fun saveGeneratedImage(
        context: Context,
        destinationUri: Uri,
        onComplete: (String) -> Unit
    ) {
        val currentSuccess = _uiState.value as? ImageGenUiState.Success ?: return
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val resultMessage = withContext(Dispatchers.IO) {
                runCatching {
                    context.applicationContext.contentResolver
                        .openOutputStream(destinationUri)
                        ?.use { out ->
                            val compressed = currentSuccess.bitmap.compress(
                                Bitmap.CompressFormat.PNG,
                                100,
                                out
                            )
                            if (!compressed) {
                                error("Failed to encode PNG image.")
                            }
                        } ?: error("Unable to open destination file.")
                    "Saved image as PNG"
                }.getOrElse { err ->
                    Log.e(TAG, "Failed saving generated image", err)
                    err.localizedMessage ?: "Failed to save image."
                }
            }
            _isSaving.value = false
            onComplete(resultMessage)
        }
    }

    companion object {
        private const val TAG = "ImageGenViewModel"

        fun provideFactory(aiService: AstraAiService): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { ImageGenViewModel(aiService) }
            }
    }
}
