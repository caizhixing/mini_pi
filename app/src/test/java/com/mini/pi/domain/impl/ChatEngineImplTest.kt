package com.mini.pi.domain.impl

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.mini.pi.core.AgentEvent
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.MessageEntry
import com.mini.pi.core.MessageRole
import com.mini.pi.core.session.JsonlSessionStore
import com.mini.pi.domain.AppSettings
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChatEngineImplTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun unconfiguredInitializeReturnsFalseAndKeepsUsableEmptyState() = runTest {
        val fixture = newFixture(temp.newFolder("unconfigured"))

        assertFalse(fixture.engine.initialize())

        val state = fixture.engine.state.value
        assertTrue(state.messages.isEmpty())
        assertEquals("", state.sessionId)
        assertEquals(0, fixture.engine.sessions.value.size)
    }

    @Test
    fun newSessionCreatesVersionOneHeaderAndRefreshesSessions() = runTest {
        val fixture = newFixture(temp.newFolder("new-session"))
        fixture.engine.initialize()
        advanceUntilIdle()

        fixture.engine.newSession()

        val files = sessionFiles(fixture.sessionsDir)
        assertEquals(1, files.size)
        assertTrue(files.first().readLines().first().contains("\"version\":1"))
        assertEquals(1, fixture.engine.sessions.value.size)
        assertEquals(fixture.engine.sessions.value.first().id, fixture.engine.state.value.sessionId)
    }

    @Test
    fun configuredInitializeBuildsAgentWithSession() = runTest {
        val fixture = newFixture(temp.newFolder("configured"), configuredSettings)

        assertTrue(fixture.engine.initialize())

        val state = fixture.engine.state.value
        assertTrue(state.sessionId.isNotBlank())
        assertEquals(listOf(MessageRole.SYSTEM), state.messages.map { it.role })
        assertTrue(state.messages.single().content.isNotBlank())
        assertEquals(1, fixture.engine.sessions.value.size)
        assertEquals(configuredSettings.model, fixture.engine.sessions.value.first().model)
    }

    @Test
    fun sendWithoutConfigurationSetsErrorMessage() = runTest {
        val fixture = newFixture(temp.newFolder("send-unconfigured"))
        fixture.engine.initialize()

        fixture.engine.send("你好")
        advanceUntilIdle()

        assertEquals("请先在设置中填写 API Key", fixture.engine.state.value.errorMessage)
    }

    @Test
    fun sendWithConfiguredSettingsPropagatesAgentFailure() = runTest {
        val fixture = newFixture(temp.newFolder("send-configured"), configuredSettings)
        fixture.engine.initialize()
        advanceUntilIdle()
        val events = mutableListOf<AgentEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            fixture.engine.events.collect { events += it }
        }

        fixture.engine.send("你好")
        val deadline = System.nanoTime() + 10_000_000_000L
        while (events.none { it is AgentEvent.Failure } && System.nanoTime() < deadline) {
            advanceUntilIdle()
        }
        advanceUntilIdle()

        val failure = events.filterIsInstance<AgentEvent.Failure>().singleOrNull()
        assertNotNull(failure)
        assertEquals(ErrorCategory.MODEL, failure?.category)
        assertFalse(fixture.engine.state.value.errorMessage.isNullOrBlank())
        assertFalse(fixture.engine.state.value.isStreaming)
    }

    @Test
    fun openSessionRestoresProjectedMessagesAndSkipsBrokenLines() = runTest {
        val fixture = newFixture(temp.newFolder("open-session"))
        val store = JsonlSessionStore.create(fixture.sessionsDir, fixture.workspace.rootPath, "test-model", fixture.clock)
        store.append(MessageEntry(store.newEntryId(), null, 1L, ChatMessage.user("上一句")))
        store.append(MessageEntry(store.newEntryId(), null, 2L, ChatMessage.assistant("上一句的回答")))
        sessionFiles(fixture.sessionsDir).first().appendText("这不是 JSON\n")
        fixture.engine.initialize()
        advanceUntilIdle()

        fixture.engine.openSession(store.sessionId)

        val state = fixture.engine.state.value
        assertEquals(store.sessionId, state.sessionId)
        assertEquals(listOf("上一句", "上一句的回答"), state.messages.map { it.content })
        assertEquals(1, fixture.engine.sessions.value.size)
    }

    @Test
    fun openSessionIgnoresUnsupportedVersionWithoutCrashing() = runTest {
        val fixture = newFixture(temp.newFolder("bad-version"))
        val directory = File(fixture.sessionsDir, "broken").apply { mkdirs() }
        val badFile = File(directory, "bad.jsonl")
        badFile.writeText("{\"type\":\"session_header\",\"version\":2,\"id\":\"bad\",\"cwd\":\"x\",\"createdAt\":1,\"model\":\"m\"}\n")
        fixture.engine.initialize()
        advanceUntilIdle()
        val stateBefore = fixture.engine.state.value

        fixture.engine.openSession("bad")
        advanceUntilIdle()

        assertEquals(stateBefore, fixture.engine.state.value)
    }

    @Test
    fun updateSettingsPersistsAndUpdatesFlow() = runTest {
        val fixture = newFixture(temp.newFolder("settings"))
        fixture.engine.initialize()
        val next = AppSettings(apiKey = "new-key", model = "new-model", readOnlyMode = true)

        fixture.engine.updateSettings(next)

        assertEquals(next, fixture.engine.settings.value)
        assertEquals(next, fixture.settingsStore.stored)
        assertEquals(1, fixture.settingsStore.saveCalls)
    }

    @Test
    fun compactWithoutAgentReturnsFalse() = runTest {
        val fixture = newFixture(temp.newFolder("compact"))
        fixture.engine.initialize()

        assertFalse(fixture.engine.compact(null))
    }

    @Test
    fun closeIsIdempotentAndStopsFurtherStateChanges() = runTest {
        val fixture = newFixture(temp.newFolder("close"), configuredSettings)
        fixture.engine.initialize()
        advanceUntilIdle()

        fixture.engine.close()
        fixture.engine.close()

        assertEquals(1, fixture.shell.killAllCalls)
        val stateBefore = fixture.engine.state.value
        fixture.engine.send("关闭后")
        advanceUntilIdle()
        assertEquals(stateBefore, fixture.engine.state.value)
    }

    @Test
    fun dataStoreSettingsStoreRoundTripsAllFields() = runTest {
        val store = DataStoreSettingsStore(FakePreferencesDataStore())

        store.load()
        assertEquals(AppSettings(), store.settings.value)

        val custom = AppSettings(
            baseUrl = "https://custom.example.com",
            apiKey = "custom-key",
            model = "custom-model",
            contextWindow = 32_000,
            keepRecentTokens = 4_000,
            maxOutputTokens = 1_024,
            autoCompactRatio = 0.65,
            maxTurns = 7,
            requestTimeoutMs = 9_000L,
            extraInstructions = "保持简洁",
            readOnlyMode = true,
        )
        store.save(custom)
        store.load()

        assertEquals(custom, store.settings.value)
    }

    @Test
    fun realDataStoreSettingsStorePersistsToPreferencesFile() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val directory = temp.newFolder("real-datastore")
            val file = File(directory, "settings.preferences_pb")
            val store = DataStoreSettingsStore(
                PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }),
            )
            store.load()
            store.save(AppSettings(apiKey = "real-key", model = "real-model"))
            store.load()

            assertEquals("real-key", store.settings.value.apiKey)
            assertEquals("real-model", store.settings.value.model)
            assertTrue(file.isFile)
            assertTrue(String(file.readBytes(), Charsets.ISO_8859_1).contains("real-key"))
        } finally {
            scope.cancel()
        }
    }
}
