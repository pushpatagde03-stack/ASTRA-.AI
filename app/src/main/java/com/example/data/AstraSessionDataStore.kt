package com.example.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AstraPersonaCatalog
import com.example.domain.ChromeWebsiteConfig
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Date
import java.util.concurrent.ConcurrentHashMap

val Context.astraSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "astra_chat_sessions"
)

data class LocalChatMessage(
    val id: String,
    val role: String,
    val text: String,
    val modeId: String,
    val hasImage: Boolean,
    val createdAtEpochMs: Long
) {
    fun toChatMessage(userId: String): ChatMessage = ChatMessage(
        id = id,
        userId = userId,
        role = role,
        text = text,
        modeId = modeId,
        hasImage = hasImage,
        createdAt = Timestamp(Date(createdAtEpochMs))
    )
}

data class LocalChatSession(
    val id: String,
    val title: String,
    val modeId: String,
    val lastMessagePreview: String,
    val messageCount: Long,
    val updatedAtEpochMs: Long,
    val messages: List<LocalChatMessage> = emptyList()
) {
    fun toConversation(userId: String): Conversation = Conversation(
        id = id,
        userId = userId,
        title = title,
        modeId = modeId,
        lastMessagePreview = lastMessagePreview,
        messageCount = messageCount,
        createdAt = Timestamp(Date(updatedAtEpochMs)),
        updatedAt = Timestamp(Date(updatedAtEpochMs))
    )
}

data class LocalSessionSnapshot(
    val activeConversationId: String? = null,
    val selectedModeId: String = AstraPersonaCatalog.modes.first().id,
    val composerDraft: String = "",
    val sessions: List<LocalChatSession> = emptyList()
)

class AstraSessionDataStore(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.astraSessionDataStore)

    private val decodedSessionsCache =
        ConcurrentHashMap<String, Pair<String?, List<LocalChatSession>>>()

    private fun activeConvKey(userId: String) = stringPreferencesKey("active_conv_$userId")
    private fun selectedModeKey(userId: String) = stringPreferencesKey("selected_mode_$userId")
    private fun composerDraftKey(userId: String) = stringPreferencesKey("composer_draft_$userId")
    private fun sessionsKey(userId: String) = stringPreferencesKey("sessions_data_$userId")

    private val websiteUrlKey = stringPreferencesKey("website_site_url")
    private val websiteGscKey = stringPreferencesKey("website_gsc_token")
    private val websiteApkKey = stringPreferencesKey("website_apk_url")

    fun observeChromeWebsiteConfig(): Flow<ChromeWebsiteConfig> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                safeLogWarn("Failed reading website SEO preferences, emitting defaults", error)
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            ChromeWebsiteConfig(
                siteUrl = prefs[websiteUrlKey] ?: "",
                googleSiteVerification = prefs[websiteGscKey] ?: "",
                apkDownloadUrl = prefs[websiteApkKey] ?: ""
            )
        }
        .flowOn(Dispatchers.Default)

    suspend fun saveChromeWebsiteConfig(config: ChromeWebsiteConfig) {
        dataStore.edit { prefs ->
            prefs[websiteUrlKey] = config.siteUrl.take(500)
            prefs[websiteGscKey] = config.googleSiteVerification.take(500)
            prefs[websiteApkKey] = config.apkDownloadUrl.take(500)
        }
    }

    fun observeUserSessionState(userId: String): Flow<LocalSessionSnapshot> {
        if (userId.isBlank()) {
            return flowOf(LocalSessionSnapshot())
        }
        return dataStore.data
            .catch { error ->
                if (error is IOException) {
                    safeLogWarn("Failed reading DataStore preferences, emitting empty defaults", error)
                    emit(emptyPreferences())
                } else {
                    throw error
                }
            }
            .map { prefs ->
                val activeConvId = prefs[activeConvKey(userId)]?.takeIf { it.isNotBlank() }
                val modeId = prefs[selectedModeKey(userId)]
                    ?.takeIf { it.isNotBlank() }
                    ?.let { AstraPersonaCatalog.findMode(it).id }
                    ?: AstraPersonaCatalog.modes.first().id
                val draft = prefs[composerDraftKey(userId)] ?: ""
                val rawSessions = prefs[sessionsKey(userId)]
                val cached = decodedSessionsCache[userId]
                val sessions = if (cached != null && cached.first == rawSessions) {
                    cached.second
                } else {
                    decodeSessions(rawSessions).also { parsed ->
                        decodedSessionsCache[userId] = rawSessions to parsed
                    }
                }
                LocalSessionSnapshot(
                    activeConversationId = activeConvId,
                    selectedModeId = modeId,
                    composerDraft = draft,
                    sessions = sessions
                )
            }
            .flowOn(Dispatchers.Default)
    }

    suspend fun saveActiveSelection(
        userId: String,
        conversationId: String?,
        modeId: String
    ) {
        if (userId.isBlank()) return
        val safeMode = AstraPersonaCatalog.findMode(modeId).id
        dataStore.edit { prefs ->
            if (conversationId.isNullOrBlank()) {
                prefs.remove(activeConvKey(userId))
            } else {
                prefs[activeConvKey(userId)] = conversationId
            }
            prefs[selectedModeKey(userId)] = safeMode
        }
    }

    suspend fun saveComposerDraft(userId: String, draft: String) {
        if (userId.isBlank()) return
        dataStore.edit { prefs ->
            if (draft.isEmpty()) {
                prefs.remove(composerDraftKey(userId))
            } else {
                prefs[composerDraftKey(userId)] = draft.take(8_000)
            }
        }
    }

    suspend fun cacheConversations(
        userId: String,
        conversations: List<Conversation>
    ) {
        if (userId.isBlank()) return
        dataStore.edit { prefs ->
            val existingById = decodeSessions(prefs[sessionsKey(userId)]).associateBy { it.id }
            val merged = conversations
                .take(MAX_CACHED_SESSIONS)
                .map { conv ->
                    val cachedMessages = existingById[conv.id]?.messages ?: emptyList()
                    LocalChatSession(
                        id = conv.id,
                        title = conv.title,
                        modeId = AstraPersonaCatalog.findMode(conv.modeId).id,
                        lastMessagePreview = conv.lastMessagePreview,
                        messageCount = conv.messageCount,
                        updatedAtEpochMs = conv.updatedAt?.toDate()?.time
                            ?: conv.createdAt?.toDate()?.time
                            ?: System.currentTimeMillis(),
                        messages = cachedMessages
                    )
                }
            prefs[sessionsKey(userId)] = encodeSessions(merged)
        }
    }

    suspend fun cacheMessages(
        userId: String,
        conversationId: String,
        messages: List<ChatMessage>
    ) {
        if (userId.isBlank() || conversationId.isBlank()) return
        dataStore.edit { prefs ->
            val existing = decodeSessions(prefs[sessionsKey(userId)]).toMutableList()
            val mappedMessages = messages
                .takeLast(MAX_CACHED_MESSAGES_PER_SESSION)
                .map { msg ->
                    LocalChatMessage(
                        id = msg.id,
                        role = msg.role,
                        text = msg.text,
                        modeId = AstraPersonaCatalog.findMode(msg.modeId).id,
                        hasImage = msg.hasImage,
                        createdAtEpochMs = msg.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
            val index = existing.indexOfFirst { it.id == conversationId }
            if (index >= 0) {
                val target = existing[index]
                existing[index] = target.copy(
                    messages = mappedMessages,
                    messageCount = maxOf(target.messageCount, mappedMessages.size.toLong()),
                    lastMessagePreview = mappedMessages.lastOrNull()?.text?.take(240)
                        ?: target.lastMessagePreview
                )
            } else if (mappedMessages.isNotEmpty()) {
                existing.add(
                    0,
                    LocalChatSession(
                        id = conversationId,
                        title = mappedMessages.firstOrNull()?.text?.take(54) ?: "Astra Thread",
                        modeId = mappedMessages.last().modeId,
                        lastMessagePreview = mappedMessages.last().text.take(240),
                        messageCount = mappedMessages.size.toLong(),
                        updatedAtEpochMs = mappedMessages.last().createdAtEpochMs,
                        messages = mappedMessages
                    )
                )
            }
            prefs[sessionsKey(userId)] = encodeSessions(existing.take(MAX_CACHED_SESSIONS))
        }
    }

    suspend fun createLocalConversation(
        userId: String,
        conversationId: String,
        title: String,
        modeId: String,
        lastMessagePreview: String
    ) {
        if (userId.isBlank() || conversationId.isBlank()) return
        val now = System.currentTimeMillis()
        val safeTitle = title.trim().ifBlank { "Astra Session" }.take(120)
        val safeMode = AstraPersonaCatalog.findMode(modeId).id
        val safePreview = lastMessagePreview.trim().take(240)
        dataStore.edit { prefs ->
            val existing = decodeSessions(prefs[sessionsKey(userId)]).toMutableList()
            val index = existing.indexOfFirst { it.id == conversationId }
            val session = if (index >= 0) {
                existing.removeAt(index).copy(
                    title = safeTitle,
                    modeId = safeMode,
                    lastMessagePreview = safePreview,
                    updatedAtEpochMs = now
                )
            } else {
                LocalChatSession(
                    id = conversationId,
                    title = safeTitle,
                    modeId = safeMode,
                    lastMessagePreview = safePreview,
                    messageCount = 0L,
                    updatedAtEpochMs = now,
                    messages = emptyList()
                )
            }
            existing.add(0, session)
            prefs[sessionsKey(userId)] = encodeSessions(existing.take(MAX_CACHED_SESSIONS))
        }
    }

    suspend fun appendLocalMessage(
        userId: String,
        conversationId: String,
        message: LocalChatMessage
    ) {
        if (userId.isBlank() || conversationId.isBlank()) return
        val safeMode = AstraPersonaCatalog.findMode(message.modeId).id
        val normalizedMsg = message.copy(modeId = safeMode)
        dataStore.edit { prefs ->
            val existing = decodeSessions(prefs[sessionsKey(userId)]).toMutableList()
            val index = existing.indexOfFirst { it.id == conversationId }
            val updatedSession = if (index >= 0) {
                val target = existing.removeAt(index)
                val updatedMessages = (target.messages + normalizedMsg)
                    .takeLast(MAX_CACHED_MESSAGES_PER_SESSION)
                target.copy(
                    modeId = safeMode,
                    lastMessagePreview = normalizedMsg.text.trim().take(240),
                    messageCount = target.messageCount + 1L,
                    updatedAtEpochMs = normalizedMsg.createdAtEpochMs,
                    messages = updatedMessages
                )
            } else {
                LocalChatSession(
                    id = conversationId,
                    title = normalizedMsg.text.trim().take(54).ifBlank { "Astra Session" },
                    modeId = safeMode,
                    lastMessagePreview = normalizedMsg.text.trim().take(240),
                    messageCount = 1L,
                    updatedAtEpochMs = normalizedMsg.createdAtEpochMs,
                    messages = listOf(normalizedMsg)
                )
            }
            existing.add(0, updatedSession)
            prefs[sessionsKey(userId)] = encodeSessions(existing.take(MAX_CACHED_SESSIONS))
        }
    }

    suspend fun removeCachedConversation(userId: String, conversationId: String) {
        if (userId.isBlank() || conversationId.isBlank()) return
        dataStore.edit { prefs ->
            val filtered = decodeSessions(prefs[sessionsKey(userId)])
                .filterNot { it.id == conversationId }
            prefs[sessionsKey(userId)] = encodeSessions(filtered)
            if (prefs[activeConvKey(userId)] == conversationId) {
                prefs.remove(activeConvKey(userId))
            }
        }
    }

    private fun encodeSessions(sessions: List<LocalChatSession>): String {
        return sessions.joinToString(separator = "\n") { session ->
            val encodedMsgs = session.messages.joinToString(separator = ";") { msg ->
                listOf(
                    enc(msg.id),
                    enc(msg.role),
                    enc(msg.text),
                    enc(msg.modeId),
                    msg.hasImage.toString(),
                    msg.createdAtEpochMs.toString()
                ).joinToString(separator = ",")
            }
            listOf(
                enc(session.id),
                enc(session.title),
                enc(session.modeId),
                enc(session.lastMessagePreview),
                session.messageCount.toString(),
                session.updatedAtEpochMs.toString(),
                encodedMsgs
            ).joinToString(separator = "|")
        }
    }

    private fun decodeSessions(raw: String?): List<LocalChatSession> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            raw.lineSequence()
                .filter { it.isNotBlank() }
                .mapNotNull { line ->
                    val parts = line.split('|')
                    if (parts.size < 7) return@mapNotNull null
                    val id = dec(parts[0])
                    if (id.isBlank()) return@mapNotNull null
                    val msgsPart = parts[6]
                    val messages = if (msgsPart.isBlank()) {
                        emptyList()
                    } else {
                        msgsPart.split(';')
                            .filter { it.isNotBlank() }
                            .mapNotNull { mStr ->
                                val mParts = mStr.split(',')
                                if (mParts.size < 6) return@mapNotNull null
                                LocalChatMessage(
                                    id = dec(mParts[0]),
                                    role = dec(mParts[1]),
                                    text = dec(mParts[2]),
                                    modeId = dec(mParts[3]),
                                    hasImage = mParts[4].toBooleanStrictOrNull() ?: false,
                                    createdAtEpochMs = mParts[5].toLongOrNull() ?: 0L
                                )
                            }
                    }
                    LocalChatSession(
                        id = id,
                        title = dec(parts[1]),
                        modeId = dec(parts[2]),
                        lastMessagePreview = dec(parts[3]),
                        messageCount = parts[4].toLongOrNull() ?: messages.size.toLong(),
                        updatedAtEpochMs = parts[5].toLongOrNull() ?: 0L,
                        messages = messages
                    )
                }
                .toList()
        } catch (e: Exception) {
            safeLogWarn("Failed to decode cached chat sessions from DataStore", e)
            emptyList()
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
    private fun dec(value: String): String = URLDecoder.decode(value, "UTF-8")

    private fun safeLogWarn(message: String, error: Throwable) {
        runCatching { Log.w(TAG, message, error) }
    }

    private companion object {
        const val TAG = "AstraSessionDataStore"
        const val MAX_CACHED_SESSIONS = 25
        const val MAX_CACHED_MESSAGES_PER_SESSION = 60
    }
}
