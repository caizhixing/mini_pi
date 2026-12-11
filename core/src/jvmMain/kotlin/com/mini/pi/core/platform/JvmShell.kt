package com.mini.pi.core.platform

import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 本地 shell：Windows 走 cmd /c，Unix / Android 走 sh -c。
 *
 * cwd 以构造参数 [workingDirectory] 为基准解析：空串或 "." 表示工作目录本身，
 * 相对路径拼在其后，绝对路径原样使用；目标目录不存在时自动创建。
 *
 * 只用 Android API 24 可用的 Process 方法（exitValue/destroy/waitFor），
 * 不用 Java 9 的 ProcessHandle / destroyForcibly / waitFor(timeout)，
 * 这些在低版本 Android 上会 NoSuchMethodError。
 * 超时或取消时杀掉进程；Windows 额外用 taskkill /T 清理子进程。
 */
class JvmShell(private val workingDirectory: String) : Shell {
    private val isWindows = System.getProperty("os.name")?.lowercase()?.contains("windows") == true
    private val shellCommand: List<String> = if (isWindows) {
        listOf("cmd.exe", "/c")
    } else if (File("/system/bin/sh").exists()) {
        listOf("/system/bin/sh", "-c")
    } else {
        listOf("sh", "-c")
    }

    private val running = mutableSetOf<Process>()

    override suspend fun run(command: String, cwd: String, timeoutMs: Long): ShellResult =
        withContext(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            val process = try {
                ProcessBuilder(shellCommand + command)
                    .directory(resolveDirectory(cwd))
                    .start()
            } catch (error: Exception) {
                return@withContext ShellResult(
                    command = command,
                    stdout = "",
                    stderr = "无法启动命令：${error.message}",
                    exitCode = 127,
                    durationMs = System.currentTimeMillis() - startedAt,
                )
            }
            synchronized(running) { running += process }

            try {
                coroutineScope {
                    val stdoutJob = async { readLimited(process.inputStream) }
                    val stderrJob = async { readLimited(process.errorStream) }
                    val finished = waitForExit(process, timeoutMs)
                    if (!finished) {
                        killProcessTree(process)
                    }
                    val stdout = withTimeoutOrNull(3_000) { stdoutJob.await() }.orEmpty()
                    val stderr = withTimeoutOrNull(3_000) { stderrJob.await() }.orEmpty()
                    ShellResult(
                        command = command,
                        stdout = stdout,
                        stderr = stderr,
                        exitCode = if (finished) runCatching { process.exitValue() }.getOrDefault(-1) else -1,
                        timedOut = !finished,
                        durationMs = System.currentTimeMillis() - startedAt,
                        truncated = stdout.length >= MAX_STREAM_CHARS || stderr.length >= MAX_STREAM_CHARS,
                    )
                }
            } finally {
                synchronized(running) { running -= process }
            }
        }

    private fun resolveDirectory(cwd: String): File {
        val base = File(workingDirectory).absoluteFile
        val target = when {
            cwd.isBlank() || cwd == "." -> base
            File(cwd).isAbsolute -> File(cwd)
            else -> File(base, cwd)
        }
        target.mkdirs()
        return target
    }

    override fun killAll() {
        val snapshot = synchronized(running) { running.toList() }
        snapshot.forEach { killProcessTree(it) }
    }

    private suspend fun waitForExit(process: Process, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (!isRunning(process)) return true
            delay(POLL_INTERVAL_MS)
        }
        return !isRunning(process)
    }

    private fun isRunning(process: Process): Boolean = try {
        process.exitValue()
        false
    } catch (_: IllegalThreadStateException) {
        true
    }

    private fun killProcessTree(process: Process) {
        if (isWindows) {
            val pid = runCatching { process.pid() }.getOrNull()
            if (pid != null) {
                runCatching {
                    ProcessBuilder("taskkill", "/F", "/T", "/PID", pid.toString())
                        .redirectErrorStream(true)
                        .start()
                        .waitFor()
                }
            }
        }
        runCatching { process.destroy() }
        val deadline = System.currentTimeMillis() + 2_000
        while (isRunning(process) && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
    }

    private fun readLimited(stream: InputStream): String {
        val buffer = CharArray(8 * 1024)
        val builder = StringBuilder()
        stream.reader(Charsets.UTF_8).use { reader ->
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                if (builder.length < MAX_STREAM_CHARS) {
                    builder.append(buffer, 0, minOf(read, MAX_STREAM_CHARS - builder.length))
                }
            }
        }
        return builder.toString()
    }

    private companion object {
        const val MAX_STREAM_CHARS = 2 * 1024 * 1024
        const val POLL_INTERVAL_MS = 25L
    }
}
