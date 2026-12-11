package com.mini.pi.core.platform

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JvmShellTest {
    private val isWindows = System.getProperty("os.name")?.lowercase()?.contains("windows") == true
    private lateinit var root: File

    @Before
    fun setUp() {
        root = Files.createTempDirectory("pico-shell").toFile()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun dotCwdResolvesToConfiguredWorkingDirectory() = runBlocking {
        val shell = JvmShell(root.absolutePath)

        val printed = printedDirectory(shell, ".")

        assertEquals(root.canonicalFile, printed)
    }

    @Test
    fun blankCwdResolvesToConfiguredWorkingDirectory() = runBlocking {
        val shell = JvmShell(root.absolutePath)

        val printed = printedDirectory(shell, "")

        assertEquals(root.canonicalFile, printed)
    }

    @Test
    fun relativeCwdResolvesUnderWorkingDirectory() = runBlocking {
        val shell = JvmShell(root.absolutePath)

        val printed = printedDirectory(shell, "sub")

        assertEquals(File(root, "sub").canonicalFile, printed)
        assertTrue(File(root, "sub").isDirectory)
    }

    @Test
    fun absoluteCwdIsUsedAsIs() = runBlocking {
        val other = Files.createTempDirectory("pico-shell-abs").toFile()
        try {
            val shell = JvmShell(root.absolutePath)

            val printed = printedDirectory(shell, other.absolutePath)

            assertEquals(other.canonicalFile, printed)
        } finally {
            other.deleteRecursively()
        }
    }

    @Test
    fun missingWorkingDirectoryIsCreated() = runBlocking {
        val nested = File(root, "deep/nested")
        val shell = JvmShell(nested.absolutePath)

        val result = shell.run("echo hello", ".", COMMAND_TIMEOUT_MS)

        assertEquals(0, result.exitCode)
        assertEquals("hello", result.stdout.trim())
        assertTrue(nested.isDirectory)
    }

    @Test
    fun echoReturnsStdoutAndExitCode() = runBlocking {
        val shell = JvmShell(root.absolutePath)

        val result = shell.run("echo hello", ".", COMMAND_TIMEOUT_MS)

        assertFalse(result.timedOut)
        assertEquals("hello", result.stdout.trim())
        assertEquals(0, result.exitCode)
    }

    @Test
    fun nonZeroExitCodeIsReturnedAsData() = runBlocking {
        val shell = JvmShell(root.absolutePath)

        val result = shell.run("exit 3", ".", COMMAND_TIMEOUT_MS)

        assertFalse(result.timedOut)
        assertEquals(3, result.exitCode)
    }

    @Test
    fun timeoutTerminatesProcess() = runBlocking {
        val shell = JvmShell(root.absolutePath)
        val command = if (isWindows) "ping -n 10 127.0.0.1" else "sleep 10"

        val startedAt = System.currentTimeMillis()
        val result = shell.run(command, ".", TIMEOUT_MS)
        val elapsed = System.currentTimeMillis() - startedAt

        assertTrue(result.timedOut)
        assertEquals(-1, result.exitCode)
        assertTrue("elapsed=$elapsed", elapsed < 5_000)
        assertEquals(0, shell.run("echo after-timeout", ".", COMMAND_TIMEOUT_MS).exitCode)
    }

    @Test
    fun killAllOnIdleShellIsSafe() = runBlocking {
        val shell = JvmShell(root.absolutePath)

        shell.killAll()

        assertEquals(0, runningCount(shell))
        assertEquals("ok", shell.run("echo ok", ".", COMMAND_TIMEOUT_MS).stdout.trim())
    }

    @Test
    fun killAllTerminatesRunningCommand() = runBlocking {
        val shell = JvmShell(root.absolutePath)
        val command = if (isWindows) "ping -n 10 127.0.0.1" else "sleep 10"

        val running = async { shell.run(command, ".", LONG_TIMEOUT_MS) }
        delay(500)
        shell.killAll()
        val result = running.await()

        assertFalse(result.timedOut)
        assertTrue("duration=${result.durationMs}", result.durationMs < 5_000)
        assertEquals(0, runningCount(shell))
        assertEquals(0, shell.run("echo after-kill", ".", COMMAND_TIMEOUT_MS).exitCode)
    }

    private suspend fun printedDirectory(shell: JvmShell, cwd: String): File {
        val command = if (isWindows) "cd" else "pwd"
        val result = shell.run(command, cwd, COMMAND_TIMEOUT_MS)
        assertEquals(0, result.exitCode)
        assertFalse("stdout 为空", result.stdout.isBlank())
        return File(result.stdout.trim()).canonicalFile
    }

    private fun runningCount(shell: JvmShell): Int {
        val field = JvmShell::class.java.getDeclaredField("running")
        field.isAccessible = true
        val value = field.get(shell) as? MutableSet<*> ?: return -1
        return value.size
    }

    private companion object {
        const val COMMAND_TIMEOUT_MS = 15_000L
        const val LONG_TIMEOUT_MS = 20_000L
        const val TIMEOUT_MS = 700L
    }
}
