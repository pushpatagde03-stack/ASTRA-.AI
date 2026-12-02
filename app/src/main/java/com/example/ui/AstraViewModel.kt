package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AstraAiService
import com.example.data.AstraRepository
import com.example.data.AstraSessionDataStore
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.LocalChatMessage
import com.example.data.LocalSessionSnapshot
import com.example.domain.AstraPersonaCatalog
import com.example.domain.PersonaMode
import com.example.domain.PromptTemplate
import com.google.firebase.Timestamp
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface StreamingState {
    data object Idle : StreamingState
    data object Preparing : StreamingState
    data class GeneratingImage(val prompt: String) : StreamingState
    data class Streaming(val partialText: String) : StreamingState
    data class Error(val message: String) : StreamingState
}

@OptIn(ExperimentalCoroutinesApi::class)
class AstraViewModel(
    private val repository: AstraRepository,
    private val aiService: AstraAiService,
    private val sessionStore: AstraSessionDataStore,
    private val currentUserId: String
) : ViewModel() {

    private val isGuestMode: Boolean = currentUserId == GUEST_USER_ID

    private val _selectedModeId = MutableStateFlow(AstraPersonaCatalog.modes.first().id)
    val selectedModeId: StateFlow<String> = _selectedModeId.asStateFlow()

    val selectedMode: PersonaMode
        get() = AstraPersonaCatalog.findMode(_selectedModeId.value)

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _attachedImageUri = MutableStateFlow<Uri?>(null)
    val attachedImageUri: StateFlow<Uri?> = _attachedImageUri.asStateFlow()

    private val _fastMode = MutableStateFlow(true)
    val fastMode: StateFlow<Boolean> = _fastMode.asStateFlow()

    private val _isImagePromptMode = MutableStateFlow(false)
    val isImagePromptMode: StateFlow<Boolean> = _isImagePromptMode.asStateFlow()

    private val _generatedBitmaps = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val generatedBitmaps: StateFlow<Map<String, Bitmap>> = _generatedBitmaps.asStateFlow()

    private val _pendingUserMessage = MutableStateFlow<ChatMessage?>(null)

    private val _streamingState = MutableStateFlow<StreamingState>(StreamingState.Idle)
    val streamingState: StateFlow<StreamingState> = _streamingState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var draftSaveJob: Job? = null
    private var userChangedSelection = false

    private val localSnapshot: StateFlow<LocalSessionSnapshot> =
        sessionStore.observeUserSessionState(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = LocalSessionSnapshot()
            )

    init {
        viewModelScope.launch {
            val saved = sessionStore.observeUserSessionState(currentUserId).first()
            if (!userChangedSelection) {
                _selectedModeId.value = saved.selectedModeId
                if (_composerText.value.isEmpty() && saved.composerDraft.isNotEmpty()) {
                    _composerText.value = saved.composerDraft
                }
                if (_activeConversationId.value == null && !saved.activeConversationId.isNullOrBlank()) {
                    _activeConversationId.value = saved.activeConversationId
                }
            }
        }
    }

    private val remoteConversationsState: StateFlow<UiState<List<Conversation>>> =
        if (isGuestMode) {
            flowOf<UiState<List<Conversation>>>(UiState.Success(emptyList()))
        } else {
            repository.observeConversations(currentUserId)
                .onEach { list ->
                    sessionStore.cacheConversations(currentUserId, list)
                }
                .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing conversations", rootError)
                    emit(UiState.Error(rootError.message ?: "Failed to load conversations"))
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = if (isGuestMode) UiState.Success(emptyList()) else UiState.Loading
        )

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        combine(remoteConversationsState, localSnapshot) { remote, local ->
            if (isGuestMode) {
                UiState.Success(local.sessions.map { it.toConversation(currentUserId) })
            } else {
                when (remote) {
                    is UiState.Success -> remote
                    is UiState.Loading -> {
                        if (local.sessions.isNotEmpty()) {
                            UiState.Success(local.sessions.map { it.toConversation(currentUserId) })
                        } else {
                            UiState.Loading
                        }
                    }
                    is UiState.Error -> {
                        if (local.sessions.isNotEmpty()) {
                            UiState.Success(local.sessions.map { it.toConversation(currentUserId) })
                        } else {
                            remote
                        }
                    }
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = if (isGuestMode) UiState.Success(emptyList()) else UiState.Loading
        )

    private val remoteMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        if (isGuestMode) {
            flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
        } else {
            _activeConversationId
                .flatMapLatest { convId ->
                    if (convId.isNullOrBlank()) {
                        flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
                    } else {
                        repository.observeMessages(currentUserId, convId)
                            .onEach { msgs ->
                                sessionStore.cacheMessages(currentUserId, convId, msgs)
                            }
                            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                            .catch { error ->
                                val firestoreError = generateSequence(error) { it.cause }
                                    .filterIsInstance<FirebaseFirestoreException>()
                                    .firstOrNull()
                                if (firestoreError == null && error is CancellationException) throw error
                                val rootError = firestoreError ?: error
                                Log.w(TAG, "Error observing messages", rootError)
                                emit(UiState.Error(rootError.message ?: "Failed to load messages"))
                            }
                    }
                }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        combine(
            _activeConversationId,
            remoteMessagesState,
            localSnapshot,
            _pendingUserMessage
        ) { convId, remote, local, pendingUser ->
            if (convId.isNullOrBlank()) {
                val base = if (pendingUser != null) listOf(pendingUser) else emptyList()
                UiState.Success(base)
            } else {
                val cachedMsgs = local.sessions
                    .firstOrNull { it.id == convId }
                    ?.messages
                    ?.map { it.toChatMessage(currentUserId) }
                    ?: emptyList()
                val baseState = if (isGuestMode) {
                    UiState.Success(cachedMsgs)
                } else {
                    when (remote) {
                        is UiState.Success -> {
                            if (remote.data.isNotEmpty() || cachedMsgs.isEmpty()) {
                                remote
                            } else {
                                UiState.Success(cachedMsgs)
                            }
                        }
                        is UiState.Loading -> {
                            if (cachedMsgs.isNotEmpty()) UiState.Success(cachedMsgs) else UiState.Loading
                        }
                        is UiState.Error -> {
                            if (cachedMsgs.isNotEmpty()) UiState.Success(cachedMsgs) else remote
                        }
                    }
                }
                if (pendingUser != null && baseState is UiState.Success) {
                    val alreadySaved = baseState.data.any {
                        it.id == pendingUser.id ||
                            (it.role == "user" && it.text == pendingUser.text)
                    }
                    if (alreadySaved) {
                        baseState
                    } else {
                        UiState.Success(baseState.data + pendingUser)
                    }
                } else {
                    baseState
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    fun toggleFastMode() {
        _fastMode.value = !_fastMode.value
    }

    fun toggleImagePromptMode() {
        _isImagePromptMode.value = !_isImagePromptMode.value
    }

    fun saveChatMessageImage(
        context: Context,
        messageId: String,
        destinationUri: Uri
    ) {
        viewModelScope.launch {
            val res = aiService.exportChatImageToUri(
                context = context,
                messageId = messageId,
                inMemoryBitmap = _generatedBitmaps.value[messageId],
                destinationUri = destinationUri
            )
            _statusBanner.value = res.getOrElse { err ->
                err.localizedMessage ?: "Failed to save image."
            }
        }
    }

    fun selectMode(modeId: String) {
        userChangedSelection = true
        val resolvedModeId = AstraPersonaCatalog.findMode(modeId).id
        _selectedModeId.value = resolvedModeId
        viewModelScope.launch {
            sessionStore.saveActiveSelection(
                userId = currentUserId,
                conversationId = _activeConversationId.value,
                modeId = resolvedModeId
            )
        }
    }

    fun updateComposerText(text: String) {
        _composerText.value = text
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(450L)
            sessionStore.saveComposerDraft(currentUserId, text)
        }
    }

    fun attachImage(uri: Uri?) {
        _attachedImageUri.value = uri
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun dismissStreamingError() {
        if (_streamingState.value is StreamingState.Error) {
            _streamingState.value = StreamingState.Idle
        }
    }

    fun startNewConversation(modeId: String = _selectedModeId.value) {
        userChangedSelection = true
        activeGenerationJob?.cancel()
        val resolvedModeId = AstraPersonaCatalog.findMode(modeId).id
        _activeConversationId.value = null
        _selectedModeId.value = resolvedModeId
        _pendingUserMessage.value = null
        _streamingState.value = StreamingState.Idle
        _attachedImageUri.value = null
        viewModelScope.launch {
            sessionStore.saveActiveSelection(
                userId = currentUserId,
                conversationId = null,
                modeId = resolvedModeId
            )
        }
    }

    fun openConversation(conversation: Conversation) {
        userChangedSelection = true
        activeGenerationJob?.cancel()
        val resolvedModeId = AstraPersonaCatalog.findMode(conversation.modeId).id
        _activeConversationId.value = conversation.id
        _selectedModeId.value = resolvedModeId
        _pendingUserMessage.value = null
        _streamingState.value = StreamingState.Idle
        _attachedImageUri.value = null
        viewModelScope.launch {
            sessionStore.saveActiveSelection(
                userId = currentUserId,
                conversationId = conversation.id,
                modeId = resolvedModeId
            )
        }
    }

    fun applyPromptTemplate(template: PromptTemplate, startFreshThread: Boolean = false) {
        if (startFreshThread) {
            startNewConversation(template.modeId)
        } else {
            selectMode(template.modeId)
        }
        updateComposerText(template.promptBody)
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (isGuestMode) {
                sessionStore.removeCachedConversation(currentUserId, conversationId)
                if (_activeConversationId.value == conversationId) {
                    _activeConversationId.value = null
                    sessionStore.saveActiveSelection(
                        userId = currentUserId,
                        conversationId = null,
                        modeId = _selectedModeId.value
                    )
                }
                return@launch
            }
            val result = repository.deleteConversation(conversationId)
            result.onSuccess {
                sessionStore.removeCachedConversation(currentUserId, conversationId)
                if (_activeConversationId.value == conversationId) {
                    _activeConversationId.value = null
                    sessionStore.saveActiveSelection(
                        userId = currentUserId,
                        conversationId = null,
                        modeId = _selectedModeId.value
                    )
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Could not delete conversation."
            }
        }
    }

    fun stopGenerating() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _pendingUserMessage.value = null
        _streamingState.value = StreamingState.Idle
    }

    fun sendScannedImage(
        context: Context,
        imageUri: Uri,
        promptText: String
    ) {
        if (_streamingState.value is StreamingState.Preparing ||
            _streamingState.value is StreamingState.GeneratingImage ||
            _streamingState.value is StreamingState.Streaming
        ) {
            return
        }
        _isImagePromptMode.value = false
        _attachedImageUri.value = imageUri
        _composerText.value = promptText
        sendMessage(context)
    }

    fun sendMessage(context: Context) {
        val rawPrompt = _composerText.value.trim()
        val imageUri = _attachedImageUri.value
        val explicitImageMode = _isImagePromptMode.value
        if (rawPrompt.isBlank() && imageUri == null) return
        if (_streamingState.value is StreamingState.Preparing ||
            _streamingState.value is StreamingState.GeneratingImage ||
            _streamingState.value is StreamingState.Streaming
        ) {
            return
        }

        val detectedImagePrompt = AstraAiService.detectChatImagePrompt(
            rawPrompt = rawPrompt,
            explicitImageMode = explicitImageMode,
            hasAttachedImage = imageUri != null
        )
        val isGeneratingImage = detectedImagePrompt != null
        val effectivePrompt = when {
            rawPrompt.isNotBlank() -> rawPrompt
            isGeneratingImage -> detectedImagePrompt.orEmpty()
            else -> "Analyze the attached image and share your key insights."
        }
        val modeId = _selectedModeId.value
        val useFastMode = _fastMode.value
        val existingHistory = (messagesState.value as? UiState.Success)?.data ?: emptyList()

        val existingConvId = _activeConversationId.value
        val isNewConversation = existingConvId.isNullOrBlank()
        val convId = existingConvId ?: if (isGuestMode) {
            "local_${UUID.randomUUID()}"
        } else {
            UUID.randomUUID().toString()
        }
        val userMsgId = "msg_${UUID.randomUUID()}"
        val modelMsgId = "msg_${UUID.randomUUID()}"
        val nowMs = System.currentTimeMillis()
        val hasImageAttachment = imageUri != null

        draftSaveJob?.cancel()
        _composerText.value = ""
        _attachedImageUri.value = null
        _isImagePromptMode.value = false
        if (isNewConversation) {
            _activeConversationId.value = convId
        }
        _pendingUserMessage.value = ChatMessage(
            id = userMsgId,
            userId = currentUserId,
            role = "user",
            text = effectivePrompt,
            modeId = modeId,
            hasImage = hasImageAttachment,
            createdAt = Timestamp.now()
        )
        _streamingState.value = if (isGeneratingImage) {
            StreamingState.GeneratingImage(detectedImagePrompt.orEmpty())
        } else {
            StreamingState.Preparing
        }
        userChangedSelection = true

        activeGenerationJob = viewModelScope.launch {
            var persistError: Throwable? = null
            val persistUserJob = launch(Dispatchers.IO) {
                runCatching {
                    sessionStore.saveComposerDraft(currentUserId, "")
                    if (isNewConversation) {
                        val generatedTitle = effectivePrompt
                            .lineSequence()
                            .firstOrNull()
                            .orEmpty()
                            .take(54)
                            .ifBlank { "Astra Session" }
                        if (isGuestMode) {
                            sessionStore.createLocalConversation(
                                userId = currentUserId,
                                conversationId = convId,
                                title = generatedTitle,
                                modeId = modeId,
                                lastMessagePreview = effectivePrompt
                            )
                        } else {
                            repository.createConversation(
                                title = generatedTitle,
                                modeId = modeId,
                                lastMessagePreview = effectivePrompt,
                                conversationId = convId
                            ).getOrThrow()
                        }
                        sessionStore.saveActiveSelection(
                            userId = currentUserId,
                            conversationId = convId,
                            modeId = modeId
                        )
                    }

                    if (isGuestMode) {
                        sessionStore.appendLocalMessage(
                            userId = currentUserId,
                            conversationId = convId,
                            message = LocalChatMessage(
                                id = userMsgId,
                                role = "user",
                                text = effectivePrompt,
                                modeId = modeId,
                                hasImage = hasImageAttachment,
                                createdAtEpochMs = nowMs
                            )
                        )
                    } else {
                        repository.addMessage(
                            conversationId = convId,
                            role = "user",
                            text = effectivePrompt,
                            modeId = modeId,
                            hasImage = hasImageAttachment,
                            messageId = userMsgId
                        ).getOrThrow()
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    persistError = err
                    Log.e(TAG, "Failed persisting user message", err)
                }
            }

            try {
                val bitmap = imageUri?.let {
                    aiService.decodeScaledBitmap(
                        context = context.applicationContext,
                        uri = it,
                        maxDimension = 768
                    )
                }

                if (isGeneratingImage) {
                    val promptForImage = detectedImagePrompt.orEmpty()
                    val imageStartNs = System.nanoTime()
                    val generatedBitmap = withTimeout(60_000L) {
                        aiService.generateImage(
                            prompt = promptForImage,
                            referenceImage = bitmap
                        )
                    }
                    val elapsedSec = ((System.nanoTime() - imageStartNs) / 1_000_000_000.0)
                        .coerceAtLeast(0.1)
                    persistUserJob.join()
                    if (persistError != null) {
                        _pendingUserMessage.value = null
                        _streamingState.value = StreamingState.Error(
                            persistError?.localizedMessage ?: "Failed to save your message."
                        )
                        return@launch
                    }
                    if (generatedBitmap == null) {
                        _pendingUserMessage.value = null
                        _streamingState.value = StreamingState.Error(
                            "The model completed without returning an image. Try refining your prompt."
                        )
                        return@launch
                    }

                    _generatedBitmaps.value = _generatedBitmaps.value + (modelMsgId to generatedBitmap)
                    val appContext = context.applicationContext
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching {
                            aiService.saveChatImage(
                                context = appContext,
                                messageId = modelMsgId,
                                bitmap = generatedBitmap
                            )
                        }.onFailure { err ->
                            Log.w(TAG, "Failed caching generated chat image to disk", err)
                        }
                    }

                    val formattedTime = String.format(java.util.Locale.US, "%.1fs", elapsedSec)
                    val captionText = "Generated image in $formattedTime for: \"$promptForImage\""
                    if (isGuestMode) {
                        sessionStore.appendLocalMessage(
                            userId = currentUserId,
                            conversationId = convId,
                            message = LocalChatMessage(
                                id = modelMsgId,
                                role = "model",
                                text = captionText,
                                modeId = modeId,
                                hasImage = true,
                                createdAtEpochMs = System.currentTimeMillis()
                            )
                        )
                    } else {
                        repository.addMessage(
                            conversationId = convId,
                            role = "model",
                            text = captionText,
                            modeId = modeId,
                            hasImage = true,
                            messageId = modelMsgId
                        ).onFailure { err ->
                            Log.e(TAG, "Failed to save model image message", err)
                        }
                        val updatedCount = existingHistory.size.toLong() + 2L
                        repository.updateConversationSummary(
                            conversationId = convId,
                            modeId = modeId,
                            lastMessagePreview = captionText.take(240),
                            messageCount = updatedCount
                        )
                    }
                    _pendingUserMessage.value = null
                    _streamingState.value = StreamingState.Idle
                    return@launch
                }

                val accumulated = StringBuilder()
                var lastUiEmitNs = 0L
                withTimeout(60_000L) {
                    aiService.streamReply(
                        modeId = modeId,
                        history = existingHistory,
                        userPrompt = effectivePrompt,
                        attachedImage = bitmap,
                        fastMode = useFastMode
                    ).collect { chunk ->
                        accumulated.append(chunk)
                        val nowNs = System.nanoTime()
                        if (lastUiEmitNs == 0L || nowNs - lastUiEmitNs >= 36_000_000L) {
                            lastUiEmitNs = nowNs
                            _streamingState.value = StreamingState.Streaming(accumulated.toString())
                        }
                    }
                }
                if (accumulated.isNotEmpty()) {
                    _streamingState.value = StreamingState.Streaming(accumulated.toString())
                }

                persistUserJob.join()
                if (persistError != null) {
                    _pendingUserMessage.value = null
                    _streamingState.value = StreamingState.Error(
                        persistError?.localizedMessage ?: "Failed to save your message."
                    )
                    return@launch
                }

                val replyText = accumulated.toString().trim()
                if (replyText.isBlank()) {
                    _pendingUserMessage.value = null
                    _streamingState.value = StreamingState.Error("Astra AI returned an empty response.")
                    return@launch
                }

                if (isGuestMode) {
                    sessionStore.appendLocalMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        message = LocalChatMessage(
                            id = modelMsgId,
                            role = "model",
                            text = replyText,
                            modeId = modeId,
                            hasImage = false,
                            createdAtEpochMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    repository.addMessage(
                        conversationId = convId,
                        role = "model",
                        text = replyText,
                        modeId = modeId,
                        hasImage = false,
                        messageId = modelMsgId
                    ).onFailure { err ->
                        Log.e(TAG, "Failed to save model reply", err)
                    }

                    val updatedCount = existingHistory.size.toLong() + 2L
                    repository.updateConversationSummary(
                        conversationId = convId,
                        modeId = modeId,
                        lastMessagePreview = replyText.take(240),
                        messageCount = updatedCount
                    )
                }
                _pendingUserMessage.value = null
                _streamingState.value = StreamingState.Idle
            } catch (e: TimeoutCancellationException) {
                persistUserJob.join()
                _pendingUserMessage.value = null
                Log.e(TAG, "Astra AI generation timed out", e)
                _streamingState.value = StreamingState.Error(
                    "Astra AI timed out after 60 seconds. Please try again."
                )
            } catch (e: QuotaExceededException) {
                persistUserJob.join()
                _pendingUserMessage.value = null
                Log.e(TAG, "Astra AI quota exceeded", e)
                _streamingState.value = StreamingState.Error(
                    "Quota exceeded. Verify your Firebase project is on the Blaze plan or try again shortly."
                )
            } catch (e: CancellationException) {
                _pendingUserMessage.value = null
                throw e
            } catch (e: Exception) {
                persistUserJob.join()
                _pendingUserMessage.value = null
                Log.e(TAG, "Astra AI generation failed", e)
                _streamingState.value = StreamingState.Error(
                    e.localizedMessage ?: "Failed to reach Astra AI."
                )
            }
        }
    }

    companion object {
        const val GUEST_USER_ID = "local_guest"
        private const val TAG = "AstraViewModel"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
