package com.mini.pi.core.platform

import com.mini.pi.core.EditOutcome
import com.mini.pi.core.FileEntry
import com.mini.pi.core.PathCheck
import com.mini.pi.core.PicoException
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.Workspace
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 基于 java.io.File 的工作区实现。所有路径 canonical 化后必须落在 root 内，
 * 否则拒绝（PRD FR-T-7）。
 */
class JvmWorkspace(root: File) : Workspace {
    private val rootFile: File = root.canonicalFile
    override val rootPath: String = rootFile.absolutePath

    init {
        if (!rootFile.exists() && !rootFile.mkdirs()) {
            throw IOException("无法创建工作区目录：$rootPath")
        }
    }

    override fun resolvePath(path: String): PathCheck {
        val raw = path.trim()
        if (raw.isEmpty()) return PathCheck.Allowed(rootFile.absolutePath)
        val candidate = File(raw).let { if (it.isAbsolute) it else File(rootFile, raw) }
        val canonical = runCatching { candidate.canonicalFile }.getOrElse {
            return PathCheck.Denied("路径无法解析：${it.message}")
        }
        val rootPrefix = rootFile.absolutePath + File.separator
        val canonicalPath = canonical.absolutePath
        val inside = canonicalPath == rootFile.absolutePath || canonicalPath.startsWith(rootPrefix)
        return if (inside) {
            PathCheck.Allowed(canonicalPath)
        } else {
            PathCheck.Denied("路径越界：$path 不在工作区 $rootPath 内")
        }
    }

    override suspend fun readText(path: String): String = withContext(Dispatchers.IO) {
        val file = requireFile(path)
        if (!file.exists()) throw IOException("文件不存在：$path")
        if (!file.isFile) throw IOException("不是文件：$path")
        if (file.length() > MAX_READ_BYTES) {
            throw IOException("文件过大（${file.length()} 字节），请用 offset/limit 分段读取")
        }
        file.readText(Charsets.UTF_8)
    }

    override suspend fun writeText(path: String, content: String, createParents: Boolean) {
        withContext(Dispatchers.IO) {
            val file = requireFile(path)
            if (createParents) {
                val parent = file.parentFile
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw IOException("无法创建父目录：${parent.absolutePath}")
                }
            }
            file.writeText(content, Charsets.UTF_8)
        }
    }

    override suspend fun list(path: String): List<FileEntry> = withContext(Dispatchers.IO) {
        val dir = requireFile(path)
        if (!dir.exists()) throw IOException("目录不存在：$path")
        if (!dir.isDirectory) throw IOException("不是目录：$path")
        val children = dir.listFiles() ?: throw IOException("无法读取目录：$path")
        children
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name })
            .map { toEntry(it) }
    }

    override suspend fun stat(path: String): FileEntry? = withContext(Dispatchers.IO) {
        val file = requireFile(path)
        if (!file.exists()) null else toEntry(file)
    }

    override suspend fun editText(
        path: String,
        oldText: String,
        newText: String,
        expectedModifiedAt: Long?,
    ): EditOutcome = withContext(Dispatchers.IO) {
        val file = requireFile(path)
        if (!file.exists()) return@withContext EditOutcome.NotFound("文件不存在：$path")
        if (!file.isFile) return@withContext EditOutcome.NotFound("不是文件：$path")
        if (expectedModifiedAt != null && file.lastModified() != expectedModifiedAt) {
            return@withContext EditOutcome.Conflict("文件已变化，请重新 read 后再 edit")
        }
        val original = file.readText(Charsets.UTF_8)
        val matches = countOccurrences(original, oldText)
        when {
            matches == 0 -> EditOutcome.NotFound("oldText 在文件中未找到")
            matches > 1 -> EditOutcome.NotUnique(matches, "oldText 在文件中出现 $matches 次，必须唯一匹配")
            else -> {
                val updated = original.replace(oldText, newText)
                file.writeText(updated, Charsets.UTF_8)
                EditOutcome.Applied(replacements = 1, modifiedAt = file.lastModified())
            }
        }
    }

    private fun requireFile(path: String): File = when (val check = resolvePath(path)) {
        is PathCheck.Allowed -> File(check.absolutePath)
        is PathCheck.Denied -> throw PicoException(ErrorCategory.TOOL, check.reason)
    }

    private fun toEntry(file: File): FileEntry {
        val relative = runCatching { file.canonicalFile.relativeTo(rootFile).invariantSeparatorsPath }
            .getOrDefault(file.name)
        return FileEntry(
            path = relative,
            name = file.name,
            isDirectory = file.isDirectory,
            sizeBytes = if (file.isDirectory) 0 else file.length(),
            modifiedAt = file.lastModified(),
        )
    }

    private fun countOccurrences(text: String, needle: String): Int {
        if (needle.isEmpty()) return 0
        var count = 0
        var index = text.indexOf(needle)
        while (index >= 0) {
            count += 1
            index = text.indexOf(needle, index + needle.length)
        }
        return count
    }

    private companion object {
        const val MAX_READ_BYTES = 2L * 1024 * 1024
    }
}
