package com.mini.pi.shared.domain

import com.mini.pi.shared.domain.impl.FakeSettingsStore
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChatEngineFactoryTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun createMakesDirectoriesAndInitializesUnconfiguredEngine() = runTest {
        val dataDir = temp.newFolder("data")
        val paths = EnginePaths(
            dataDir = dataDir,
            workspaceDir = File(dataDir, "workspace"),
            sessionsDir = File(dataDir, "sessions"),
            osName = "TestOS",
        )
        val engine = ChatEngineFactory.create(paths, FakeSettingsStore(AppSettings()), backgroundScope)
        try {
            assertFalse(engine.initialize())
            assertTrue(paths.workspaceDir.isDirectory)
            assertTrue(paths.sessionsDir.isDirectory)
        } finally {
            engine.close()
        }
    }
}
