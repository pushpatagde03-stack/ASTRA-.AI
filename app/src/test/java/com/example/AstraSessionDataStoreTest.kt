package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.AstraSessionDataStore
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.LocalChatMessage
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Date

class AstraSessionDataStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createStore(scope: kotlinx.coroutines.CoroutineScope): AstraSessionDataStore {
        val file = File(tempFolder.root, "test_astra_sessions.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )
        return AstraSessionDataStore(dataStore)
    }

    @Test
    fun `persists and restores active conversation, mode, draft, and cached messages`() = runTest {
        val store = createStore(backgroundScope)
        val uid = "user_test_1"

        store.saveActiveSelection(uid, "conv_42", "code_architect")
        store.saveComposerDraft(uid, "Draft architecture question")
        store.cacheConversations(
            uid,
            listOf(
                Conversation(
                    id = "conv_42",
                    userId = uid,
                    title = "Kotlin Coroutines",
                    modeId = "code_architect",
                    lastMessagePreview = "Use structured concurrency.",
                    messageCount = 2L,
                    updatedAt = Timestamp(Date(1700000000000L))
                )
            )
        )
        store.cacheMessages(
            uid,
            "conv_42",
            listOf(
                ChatMessage(
                    id = "m1",
                    userId = uid,
                    role = "user",
                    text = "Explain StateFlow",
                    modeId = "code_architect",
                    hasImage = false,
                    createdAt = Timestamp(Date(1700000000000L))
                ),
                ChatMessage(
                    id = "m2",
                    userId = uid,
                    role = "model",
                    text = "Use structured concurrency.",
                    modeId = "code_architect",
                    hasImage = false,
                    createdAt = Timestamp(Date(1700000001000L))
                )
            )
        )

        val restored = store.observeUserSessionState(uid).first()
        assertEquals("conv_42", restored.activeConversationId)
        assertEquals("code_architect", restored.selectedModeId)
        assertEquals("Draft architecture question", restored.composerDraft)
        assertEquals(1, restored.sessions.size)
        assertEquals(2, restored.sessions.first().messages.size)
        assertEquals("Explain StateFlow", restored.sessions.first().messages.first().text)

        store.removeCachedConversation(uid, "conv_42")
        val afterDelete = store.observeUserSessionState(uid).first()
        assertNull(afterDelete.activeConversationId)
        assertEquals(0, afterDelete.sessions.size)
    }

    @Test
    fun `guest mode creates local sessions and appends messages without sign-in`() = runTest {
        val store = createStore(backgroundScope)
        val guestId = "local_guest"

        store.createLocalConversation(
            userId = guestId,
            conversationId = "local_1",
            title = "Guest Prompt",
            modeId = "editorial_muse",
            lastMessagePreview = "Hello Astra"
        )
        store.appendLocalMessage(
            userId = guestId,
            conversationId = "local_1",
            message = LocalChatMessage(
                id = "m_u1",
                role = "user",
                text = "Hello Astra",
                modeId = "editorial_muse",
                hasImage = false,
                createdAtEpochMs = 1700000000000L
            )
        )
        store.appendLocalMessage(
            userId = guestId,
            conversationId = "local_1",
            message = LocalChatMessage(
                id = "m_a1",
                role = "model",
                text = "Welcome to Astra AI.",
                modeId = "editorial_muse",
                hasImage = false,
                createdAtEpochMs = 1700000001000L
            )
        )

        val snapshot = store.observeUserSessionState(guestId).first()
        assertEquals(1, snapshot.sessions.size)
        assertEquals(2L, snapshot.sessions.first().messageCount)
        assertEquals(2, snapshot.sessions.first().messages.size)
        assertEquals("Welcome to Astra AI.", snapshot.sessions.first().messages.last().text)
    }
}
