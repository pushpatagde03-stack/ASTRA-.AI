package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOut
import com.example.data.AstraAiService
import com.example.data.AstraRepository
import com.example.data.AstraSessionDataStore
import com.example.data.Conversation
import com.example.domain.AstraPersonaCatalog
import com.example.ui.AstraViewModel
import com.example.ui.ImageGenViewModel
import com.example.ui.UiState
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class AstraTab(val labelRes: Int) {
    CHAT(R.string.nav_chat),
    IMAGINE(R.string.nav_imagine),
    MODES(R.string.nav_modes),
    STUDIO(R.string.nav_studio)
}

@Composable
fun AstraHomeScreen(
    currentUserId: String,
    userEmail: String?,
    isSignedIn: Boolean,
    onRequestSignIn: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AstraViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AstraViewModel(
                    repository = AstraRepository(db),
                    aiService = AstraAiService(),
                    sessionStore = AstraSessionDataStore(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val imageGenViewModel: ImageGenViewModel = viewModel(
        key = "imagine_$currentUserId",
        factory = ImageGenViewModel.provideFactory(AstraAiService())
    )

    val selectedModeId by viewModel.selectedModeId.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AstraTab.CHAT) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val chatListState = rememberLazyListState()
    val imagineScrollState = rememberScrollState()
    val modesListState = rememberLazyListState()
    val studioListState = rememberLazyListState()

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    BackHandler(enabled = drawerState.isOpen || currentTab != AstraTab.CHAT) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            currentTab = AstraTab.CHAT
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentTab == AstraTab.CHAT,
        drawerContent = {
            AstraHistoryDrawerContent(
                userEmail = userEmail,
                isSignedIn = isSignedIn,
                conversationsState = conversationsState,
                activeConversationId = activeConversationId,
                onSelectConversation = { conv ->
                    viewModel.openConversation(conv)
                    currentTab = AstraTab.CHAT
                    scope.launch { drawerState.close() }
                },
                onDeleteConversation = { convId ->
                    viewModel.deleteConversation(convId)
                },
                onNewChat = {
                    viewModel.startNewConversation()
                    currentTab = AstraTab.CHAT
                    scope.launch { drawerState.close() }
                },
                onSignIn = {
                    scope.launch { drawerState.close() }
                    onRequestSignIn()
                },
                onSignOut = {
                    scope.launch { drawerState.close() }
                    signOut(credentialManager, scope, onSignOutComplete = onSignedOut)
                }
            )
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(modifier = Modifier.navigationBarsPadding()) {
                            AstraTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = when (tab) {
                                                AstraTab.CHAT -> Icons.Rounded.ChatBubbleOutline
                                                AstraTab.IMAGINE -> Icons.Rounded.Brush
                                                AstraTab.MODES -> Icons.Rounded.Tune
                                                AstraTab.STUDIO -> Icons.Rounded.Public
                                            },
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            AstraTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = when (tab) {
                                                AstraTab.CHAT -> Icons.Rounded.ChatBubbleOutline
                                                AstraTab.IMAGINE -> Icons.Rounded.Brush
                                                AstraTab.MODES -> Icons.Rounded.Tune
                                                AstraTab.STUDIO -> Icons.Rounded.Public
                                            },
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Crossfade(
                        targetState = currentTab,
                        animationSpec = tween(durationMillis = 180),
                        label = "astra_tab_crossfade",
                        modifier = Modifier.weight(1f)
                    ) { tab ->
                        when (tab) {
                            AstraTab.CHAT -> ChatTabHost(
                                viewModel = viewModel,
                                selectedModeId = selectedModeId,
                                listState = chatListState,
                                onOpenHistory = { scope.launch { drawerState.open() } },
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                            AstraTab.IMAGINE -> ImageTabHost(
                                imageGenViewModel = imageGenViewModel,
                                scrollState = imagineScrollState,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                            AstraTab.MODES -> ModesScreen(
                                selectedModeId = selectedModeId,
                                onActivateMode = { modeId ->
                                    viewModel.selectMode(modeId)
                                    currentTab = AstraTab.CHAT
                                },
                                onUseTemplate = { tpl ->
                                    viewModel.applyPromptTemplate(tpl, startFreshThread = false)
                                    currentTab = AstraTab.CHAT
                                },
                                listState = modesListState
                            )
                            AstraTab.STUDIO -> ChromeStudioScreen(
                                selectedModeId = selectedModeId,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                listState = studioListState
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTabHost(
    viewModel: AstraViewModel,
    selectedModeId: String,
    listState: LazyListState,
    onOpenHistory: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val fastMode by viewModel.fastMode.collectAsStateWithLifecycle()
    val isImagePromptMode by viewModel.isImagePromptMode.collectAsStateWithLifecycle()
    val generatedBitmaps by viewModel.generatedBitmaps.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val streamingState by viewModel.streamingState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val attachedImageUri by viewModel.attachedImageUri.collectAsStateWithLifecycle()

    ChatScreen(
        selectedModeId = selectedModeId,
        fastMode = fastMode,
        isImagePromptMode = isImagePromptMode,
        messagesState = messagesState,
        streamingState = streamingState,
        generatedBitmaps = generatedBitmaps,
        composerText = composerText,
        attachedImageUri = attachedImageUri,
        onToggleFastMode = viewModel::toggleFastMode,
        onToggleImagePromptMode = viewModel::toggleImagePromptMode,
        onSelectMode = viewModel::selectMode,
        onComposerChange = viewModel::updateComposerText,
        onAttachImage = viewModel::attachImage,
        onSend = { viewModel.sendMessage(context) },
        onStopGenerating = viewModel::stopGenerating,
        onDismissError = viewModel::dismissStreamingError,
        onApplyTemplate = { tpl -> viewModel.applyPromptTemplate(tpl) },
        onOpenHistory = onOpenHistory,
        onNewChat = { viewModel.startNewConversation() },
        onSaveChatImage = { msgId, destUri ->
            viewModel.saveChatMessageImage(context, msgId, destUri)
        },
        listState = listState,
        onMessageCopied = { onShowMessage("Copied response to clipboard") },
        onVoiceStatusMessage = onShowMessage,
        onScanAndAnswer = { uri, prompt ->
            viewModel.sendScannedImage(context, uri, prompt)
        }
    )
}

@Composable
private fun ImageTabHost(
    imageGenViewModel: ImageGenViewModel,
    scrollState: ScrollState,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val imageGenUiState by imageGenViewModel.uiState.collectAsStateWithLifecycle()
    val imagePromptText by imageGenViewModel.promptText.collectAsStateWithLifecycle()
    val imageSelectedAspect by imageGenViewModel.selectedAspect.collectAsStateWithLifecycle()
    val imageReferenceUri by imageGenViewModel.referenceImageUri.collectAsStateWithLifecycle()
    val isSavingImage by imageGenViewModel.isSaving.collectAsStateWithLifecycle()

    ImageStudioScreen(
        uiState = imageGenUiState,
        promptText = imagePromptText,
        selectedAspect = imageSelectedAspect,
        referenceImageUri = imageReferenceUri,
        isSaving = isSavingImage,
        onPromptChange = imageGenViewModel::updatePrompt,
        onSelectAspect = imageGenViewModel::selectAspect,
        onAttachReferenceImage = imageGenViewModel::attachReferenceImage,
        onApplyPreset = imageGenViewModel::applyPreset,
        onGenerate = { imageGenViewModel.generateImage(context) },
        onSavePng = { uri ->
            imageGenViewModel.saveGeneratedImage(context, uri, onShowMessage)
        },
        onDismissError = imageGenViewModel::dismissError,
        scrollState = scrollState,
        onEditCurrent = {
            imageGenViewModel.useCurrentImageForEdit(context)
            onShowMessage("Image loaded as reference — describe your edit above.")
        }
    )
}

@Composable
private fun AstraHistoryDrawerContent(
    userEmail: String?,
    isSignedIn: Boolean,
    conversationsState: UiState<List<Conversation>>,
    activeConversationId: String?,
    onSelectConversation: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onNewChat: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    ModalDrawerSheet(modifier = Modifier.width(308.dp)) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 14.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                TextButton(
                    onClick = onNewChat,
                    modifier = Modifier.testTag("drawer_new_chat")
                ) {
                    Text(stringResource(R.string.new_chat))
                }
            }

            Text(
                text = if (isSignedIn && !userEmail.isNullOrBlank()) {
                    userEmail
                } else {
                    stringResource(R.string.guest_mode_label)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 10.dp)
            )

            HorizontalDivider()
            Spacer(modifier = Modifier.height(10.dp))

            Box(modifier = Modifier.weight(1f)) {
                when (conversationsState) {
                    is UiState.Loading -> {
                        Text(
                            text = "Loading threads…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is UiState.Error -> {
                        Text(
                            text = conversationsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    is UiState.Success -> {
                        val list = conversationsState.data
                        if (list.isEmpty()) {
                            Text(
                                text = stringResource(R.string.empty_history),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(list, key = { it.id }) { conv ->
                                    val modeName = AstraPersonaCatalog.findMode(conv.modeId).name
                                    NavigationDrawerItem(
                                        selected = conv.id == activeConversationId,
                                        onClick = { onSelectConversation(conv) },
                                        label = {
                                            Column {
                                                Text(
                                                    text = conv.title,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                Text(
                                                    text = modeName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        },
                                        badge = {
                                            IconButton(
                                                onClick = { onDeleteConversation(conv.id) },
                                                modifier = Modifier.testTag("delete_conv_${conv.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete conversation"
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))
            if (isSignedIn) {
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(stringResource(R.string.sign_out))
                }
            } else {
                TextButton(
                    onClick = onSignIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_in_cloud_sync_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Login,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(stringResource(R.string.sign_in_cloud_sync))
                }
            }
            Text(
                text = stringResource(R.string.made_by_credit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 4.dp)
                    .testTag("drawer_creator_credit")
            )
        }
    }
}
