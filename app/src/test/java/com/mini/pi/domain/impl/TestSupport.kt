package com.mini.pi.domain.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.Clock
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.NoopCompactor
import com.mini.pi.core.ProviderEvent
import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.prompt.PicoPromptBuilder
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.domain.AppSettings
import com.mini.pi.domain.SettingsStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

internal class FakeSettingsStore(initial: AppSettings) : SettingsStore {
    var stored: AppSettings = initial
    var loadCalls: Int = 0
    var saveCalls: Int = 0
    private val current = MutableStateFlow(initial)
    override val settings: StateFlow<AppSettings> = current.asStateFlow()

    override suspend fun load() {
        loadCalls += 1
        current.value = stored
    }

    override suspend fun save(settings: AppSettings) {
        saveCalls += 1
        stored = settings
        current.value = settings
    }
}

internal class FakeLlmProvider : LlmProvider {
    val requests: MutableList<LlmRequest> = mutableListOf()
    override val name: String = "fake"

    override fun complete(request: LlmRequest): Flow<ProviderEvent> = flow {
        requests += request
        emit(ProviderEvent.Failed(ErrorCategory.MODEL, "fake provider 未实现"))
    }
}

internal class FakeShell : Shell {
    var killAllCalls: Int = 0
    val commands: MutableList<String> = mutableListOf()

    override suspend fun run(command: String, cwd: String, timeoutMs: Long): ShellResult {
        commands += command
        return ShellResult(command = command, stdout = "", stderr = "", exitCode = 0)
    }

    override fun killAll() {
        killAllCalls += 1
    }
}

internal class FakeClock(private var currentMillis: Long = 1_000L) : Clock {
    override fun nowMillis(): Long {
        currentMillis += 1
        return currentMillis
    }

    override fun nowIso(): String = "2026-01-01T00:00:00Z"
}

internal class RecordingTool(private val toolName: String) : com.mini.pi.core.tool.AgentTool {
    var executions: Int = 0
    override val spec: ToolSpec = ToolSpec(
        name = toolName,
        label = toolName,
        description = "test tool",
        parametersJson = "{\"type\":\"object\"}",
    )

    override suspend fun execute(call: ToolCall): ToolResult {
        executions += 1
        return ToolResult(call.id, call.name, "ok")
    }
}

internal class FakePreferencesDataStore : DataStore<Preferences> {
    private val current = MutableStateFlow<Preferences>(emptyPreferences())
    override val data: Flow<Preferences> = current

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        val updated = transform(current.value.toMutablePreferences())
        current.value = updated
        return updated
    }
}

internal class EngineFixture(
    root: File,
    val settingsStore: FakeSettingsStore,
    parentScope: CoroutineScope,
) {
    val workspaceDir: File = File(root, "workspace").apply { mkdirs() }
    val sessionsDir: File = File(root, "sessions").apply { mkdirs() }
    val workspace = JvmWorkspace(workspaceDir)
    val shell = FakeShell()
    val clock = FakeClock()
    val provider = FakeLlmProvider()
    val engine: ChatEngineImpl = ChatEngineImpl(
        settingsStore = settingsStore,
        workspace = workspace,
        shell = shell,
        providerFactory = { provider },
        compactorFactory = { _, _ -> NoopCompactor },
        promptBuilderFactory = { environment -> PicoPromptBuilder(workspace, environment) },
        sessionsDir = sessionsDir,
        clock = clock,
        parentScope = parentScope,
    )
}

internal fun TestScope.newFixture(root: File, settings: AppSettings = AppSettings()): EngineFixture =
    EngineFixture(
        root = root,
        settingsStore = FakeSettingsStore(settings),
        parentScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
    )

internal fun TestScope.collectRequests(broker: ConfirmationBroker): MutableList<ConfirmationRequest> {
    val requests = mutableListOf<ConfirmationRequest>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        broker.requests.collect { requests += it }
    }
    return requests
}

internal val configuredSettings: AppSettings = AppSettings(
    baseUrl = "https://api.example.com",
    apiKey = "test-key",
    model = "test-model",
)

internal fun sessionFiles(root: File): List<File> =
    root.walkTopDown().filter { it.isFile && it.extension == "jsonl" }.toList()
