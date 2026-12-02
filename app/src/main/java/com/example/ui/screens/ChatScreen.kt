package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.data.ChatMessage
import com.example.domain.AstraPersonaCatalog
import com.example.domain.PromptTemplate
import com.example.ui.StreamingState
import com.example.ui.UiState
import com.example.ui.components.AstraChatComposer
import com.example.ui.components.AstraChatHeader
import com.example.ui.components.AstraEmptyObservatory
import com.example.ui.components.AstraMessageList
import com.example.ui.components.CameraScanDialog
import com.example.ui.components.rememberSpeechToTextController
import com.example.ui.theme.AstraAiTheme

@Composable
fun ChatScreen(
    selectedModeId: String,
    fastMode: Boolean,
    isImagePromptMode: Boolean,
    messagesState: UiState<List<ChatMessage>>,
    streamingState: StreamingState,
    generatedBitmaps: Map<String, Bitmap>,
    composerText: String,
    attachedImageUri: Uri?,
    onToggleFastMode: () -> Unit,
    onToggleImagePromptMode: () -> Unit,
    onSelectMode: (String) -> Unit,
    onComposerChange: (String) -> Unit,
    onAttachImage: (Uri?) -> Unit,
    onSend: () -> Unit,
    onStopGenerating: () -> Unit,
    onDismissError: () -> Unit,
    onApplyTemplate: (PromptTemplate) -> Unit,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit,
    onSaveChatImage: (messageId: String, destinationUri: Uri) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onMessageCopied: () -> Unit = {},
    onVoiceStatusMessage: (String) -> Unit = {},
    onScanAndAnswer: (Uri, String) -> Unit = { _, _ -> }
) {
    val activeMode = remember(selectedModeId) { AstraPersonaCatalog.findMode(selectedModeId) }
    var pendingSaveMessageId by remember { mutableStateOf<String?>(null) }
    var showScannerDialog by remember { mutableStateOf(false) }
    val speechController = rememberSpeechToTextController(
        currentText = composerText,
        onTextUpdated = onComposerChange,
        onStatusMessage = onVoiceStatusMessage
    )
    val isNearBottom by remember(listState) {
        derivedStateOf {
            val totalItems = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems <= 2 || lastVisible >= totalItems - 2
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachImage(uri)
        }
    }

    val saveChatImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val msgId = pendingSaveMessageId
        pendingSaveMessageId = null
        if (uri != null && !msgId.isNullOrBlank()) {
            onSaveChatImage(msgId, uri)
        }
    }

    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()

    LaunchedEffect(
        messages.size,
        streamingState is StreamingState.Preparing || streamingState is StreamingState.GeneratingImage
    ) {
        val hasStreamBubble = streamingState is StreamingState.Streaming ||
            streamingState is StreamingState.Preparing ||
            streamingState is StreamingState.GeneratingImage
        val total = messages.size + if (hasStreamBubble) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    LaunchedEffect((streamingState as? StreamingState.Streaming)?.partialText?.length) {
        if (streamingState is StreamingState.Streaming && isNearBottom) {
            val total = messages.size + 1
            if (total > 0) {
                listState.scrollToItem(total - 1, Int.MAX_VALUE / 2)
            }
        }
    }

    val isGenerating = streamingState is StreamingState.Preparing ||
        streamingState is StreamingState.GeneratingImage ||
        streamingState is StreamingState.Streaming

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        AstraChatHeader(
            selectedModeId = selectedModeId,
            activeMode = activeMode,
            fastMode = fastMode,
            onToggleFastMode = onToggleFastMode,
            onSelectMode = onSelectMode,
            onOpenHistory = onOpenHistory,
            onNewChat = onNewChat
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                text = messagesState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (messages.isEmpty() && streamingState is StreamingState.Idle) {
                        AstraEmptyObservatory(
                            activeMode = activeMode,
                            templates = AstraPersonaCatalog.templates
                                .filter { it.modeId == activeMode.id }
                                .ifEmpty { AstraPersonaCatalog.templates.take(3) },
                            onApplyTemplate = onApplyTemplate,
                            onOpenScanner = {
                                speechController.stopListening()
                                showScannerDialog = true
                            },
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxSize()
                        )
                    } else {
                        AstraMessageList(
                            messages = messages,
                            streamingState = streamingState,
                            generatedBitmaps = generatedBitmaps,
                            listState = listState,
                            onCopyMessage = { onMessageCopied() },
                            onSaveGeneratedImage = { msgId ->
                                pendingSaveMessageId = msgId
                                saveChatImageLauncher.launch("astra_chat_${System.currentTimeMillis()}.png")
                            },
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxSize()
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = streamingState is StreamingState.Error) {
            val errMsg = (streamingState as? StreamingState.Error)?.message.orEmpty()
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissError) {
                        Text("Dismiss")
                    }
                }
            }
        }

        AstraChatComposer(
            composerText = composerText,
            attachedImageUri = attachedImageUri,
            isGenerating = isGenerating,
            isImageMode = isImagePromptMode,
            onToggleImageMode = onToggleImagePromptMode,
            onComposerChange = onComposerChange,
            onPickImage = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRemoveImage = { onAttachImage(null) },
            onSend = {
                speechController.stopListening()
                onSend()
            },
            onStopGenerating = onStopGenerating,
            isListening = speechController.isListening,
            onMicClick = speechController::toggleListening,
            onOpenScanner = {
                speechController.stopListening()
                showScannerDialog = true
            }
        )
    }

    if (showScannerDialog) {
        CameraScanDialog(
            initialQuestion = composerText,
            onScanAndAnswer = { uri, prompt ->
                showScannerDialog = false
                onScanAndAnswer(uri, prompt)
            },
            onAttachOnly = { uri, optionalPrompt ->
                showScannerDialog = false
                onAttachImage(uri)
                if (optionalPrompt.isNotBlank()) {
                    onComposerChange(optionalPrompt)
                }
            },
            onDismiss = { showScannerDialog = false }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChatScreenPreview() {
    AstraAiTheme(darkTheme = false) {
        ChatScreen(
            selectedModeId = "astral_core",
            fastMode = true,
            isImagePromptMode = false,
            messagesState = UiState.Success(
                listOf(
                    ChatMessage(id = "1", role = "user", text = "Outline Astra AI's tone of voice."),
                    ChatMessage(
                        id = "2",
                        role = "model",
                        text = "Astra AI communicates with crisp clarity, warm authority, and zero filler."
                    )
                )
            ),
            streamingState = StreamingState.Idle,
            generatedBitmaps = emptyMap(),
            composerText = "",
            attachedImageUri = null,
            onToggleFastMode = {},
            onToggleImagePromptMode = {},
            onSelectMode = {},
            onComposerChange = {},
            onAttachImage = {},
            onSend = {},
            onStopGenerating = {},
            onDismissError = {},
            onApplyTemplate = {},
            onOpenHistory = {},
            onNewChat = {},
            onSaveChatImage = { _, _ -> }
        )
    }
}
