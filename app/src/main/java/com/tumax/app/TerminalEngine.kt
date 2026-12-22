package com.tumax.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class TerminalEngine(private val context: Context) {

    private val workDir = File(context.filesDir, "tumax").apply { mkdirs() }
    private val binDir = File(workDir, "bin").apply { mkdirs() }
    private val downloadsDir = File(workDir, "downloads").apply { mkdirs() }
    private val historyFile = File(workDir, "history.txt")

    private val historyList: MutableList<String> = loadHistory()

    private fun loadHistory(): MutableList<String> {
        if (!historyFile.exists()) return mutableListOf()
        return historyFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeLast(200)
            .toMutableList()
    }

    fun getHistory(): List<String> = historyList.toList()

    fun recordCommand(cmd: String) {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("!")) return
        if (historyList.lastOrNull() != trimmed) {
            historyList.add(trimmed)
            if (historyList.size > 200) historyList.removeAt(0)
            historyFile.writeText(historyList.joinToString("\n") + "\n")
        }
    }

    fun resolveHistoryShortcut(input: String): String? {
        val trimmed = input.trim()
        if (!trimmed.startsWith("!")) return null
        val token = trimmed.removePrefix("!").trim()
        if (token.equals("!", ignoreCase = true)) return historyList.lastOrNull()
        val idx = token.toIntOrNull() ?: return null
        return historyList.getOrNull(idx - 1)
    }

    suspend fun execute(rawInput: String): String {
        val input = rawInput.trim()
        if (input.isEmpty()) return ""

        val parts = input.split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].lowercase()
        val arg = parts.getOrElse(1) { "" }.trim()

        return when (cmd) {
            "help" -> helpText()
            "ver" -> "tumax [Version 1.0.3] - Android CMD, Launcher & Tool Explorer"
            "pwd" -> workDir.absolutePath
            "dir", "ls" -> listFiles(workDir)
            "tools" -> listTools()
            "history" -> formatHistory(arg)
            "history-clear" -> clearHistory()
            "systeminfo" -> systemInfo()
            "type", "cat" -> readFile(arg)
            "del", "rm" -> deleteFile(arg)
            "echo" -> arg
            "open" -> openTarget(arg)
            "search" -> InternetSearch.searchWeb(arg)
            "search-tools" -> InternetSearch.searchGitHubTools(arg)
            "termux-tools" -> {
                val partsArg = arg.split(Regex("\\s+")).filter { it.isNotBlank() }
                val lastNum = partsArg.lastOrNull()?.toIntOrNull()
                val page = lastNum ?: 1
                val q = if (lastNum != null) partsArg.dropLast(1).joinToString(" ") else arg
                InternetSearch.searchTermuxTopic(q, page)
            }
            "curl" -> fetchUrl(arg)
            "wget", "download" -> downloadFile(arg, downloadsDir)
            "install-tool" -> installTool(arg)
            "sh" -> runShell(arg)
            else -> "Unknown command: $cmd. Type 'help' for available commands."
        }
    }

    private fun formatHistory(arg: String): String {
        if (historyList.isEmpty()) return "(history is empty)"
        val limit = arg.toIntOrNull()?.coerceAtLeast(1) ?: historyList.size
        val startIndex = (historyList.size - limit).coerceAtLeast(0)
        return buildString {
            appendLine("=== Command History ===")
            for (i in startIndex until historyList.size) {
                appendLine("${i + 1}: ${historyList[i]}")
            }
            appendLine("Tip: use '!<number>' or '!!' to re-run.")
        }.trimEnd()
    }

    private fun clearHistory(): String {
        historyList.clear()
        if (historyFile.exists()) historyFile.delete()
        return "History cleared."
    }

    private fun helpText() = """
        === tumax Commands ===
        System     : help | ver | pwd | dir | systeminfo | cls
        History    : history [n] | history-clear | !<n> | !!
        Files      : type <file> | del <file> | echo <text>
        Launch     : open <url|wifi>
        Search     : search <query> | search-tools <keyword> | termux-tools [query] [page]
        Web/Tools  : curl <url> | wget <url> [name] | install-tool <url> <name> | tools
        Shell      : sh <cmd>
    """.trimIndent()

    private fun systemInfo() = """
        Device     : ${Build.MANUFACTURER} ${Build.MODEL}
        Android    : ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})
        Arch       : ${Build.SUPPORTED_ABIS.joinToString(", ")}
        Patch      : ${Build.VERSION.SECURITY_PATCH}
    """.trimIndent()

    private fun listFiles(dir: File): String {
        val files = dir.listFiles().orEmpty().sortedBy { it.name }
        if (files.isEmpty()) return "(empty)"
        return files.joinToString("\n") { f ->
            if (f.isDirectory) "[DIR]  ${f.name}/" else "[FILE] ${f.name} (${f.length()} bytes)"
        }
    }

    private fun listTools(): String = buildString {
        appendLine("=== Installed Tools (bin/) ===")
        val bins = binDir.listFiles().orEmpty()
        if (bins.isEmpty()) appendLine("  (none) -> use: install-tool <url> <name>")
        else bins.forEach { appendLine("  ${it.name} (${it.length()} bytes)") }

        appendLine("=== Downloads (downloads/) ===")
        val dls = downloadsDir.listFiles().orEmpty()
        if (dls.isEmpty()) appendLine("  (none)")
        else dls.forEach { appendLine("  ${it.name} (${it.length()} bytes)") }
    }.trimEnd()

    private fun readFile(name: String): String {
        if (name.isBlank()) return "Usage: type <relative_path>"
        val file = File(workDir, name)
        if (!file.exists()) return "File not found: $name"
        return file.readText().take(8000)
    }

    private fun deleteFile(name: String): String {
        if (name.isBlank()) return "Usage: del <relative_path>"
        val file = File(workDir, name)
        return if (file.exists() && file.delete()) "Deleted: $name" else "Cannot delete: $name"
    }

    private fun openTarget(arg: String): String {
        return try {
            val intent = when {
                arg.equals("wifi", ignoreCase = true) -> Intent(Settings.ACTION_WIFI_SETTINGS)
                arg.startsWith("http://") || arg.startsWith("https://") ->
                    Intent(Intent.ACTION_VIEW, Uri.parse(arg))
                else -> return "Usage: open <https://url | wifi>"
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Opened: $arg"
        } catch (e: Exception) {
            "Failed to open: ${e.message}"
        }
    }

    private suspend fun fetchUrl(urlStr: String): String = withContext(Dispatchers.IO) {
        if (urlStr.isBlank()) return@withContext "Usage: curl <url>"
        return@withContext try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                instanceFollowRedirects = true
            }
            val code = conn.responseCode
            val contentType = conn.contentType ?: "unknown"
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty().take(3000)
            conn.disconnect()
            "HTTP $code ($contentType)\n---\n$body"
        } catch (e: Exception) {
            "curl error: ${e.message}"
        }
    }

    private suspend fun downloadFile(arg: String, targetDir: File): String = withContext(Dispatchers.IO) {
        val tokens = arg.split(Regex("\\s+"))
        if (tokens.isEmpty() || tokens[0].isBlank()) return@withContext "Usage: wget <url> [filename]"
        val urlStr = tokens[0]
        val fileName = tokens.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?: urlStr.substringAfterLast('/').substringBefore('?').ifBlank { "downloaded_file" }
        return@withContext try {
            val outFile = File(targetDir, fileName)
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 15000
            }
            conn.inputStream.use { input -> outFile.outputStream().use { input.copyTo(it) } }
            conn.disconnect()
            "Saved: ${outFile.relativeTo(workDir).path} (${outFile.length()} bytes)"
        } catch (e: Exception) {
            "Download error: ${e.message}"
        }
    }

    private suspend fun installTool(arg: String): String {
        val tokens = arg.split(Regex("\\s+"))
        if (tokens.size < 2) return "Usage: install-tool <direct_url> <name>"
        val result = downloadFile("${tokens[0]} ${tokens[1]}", binDir)
        File(binDir, tokens[1]).takeIf { it.exists() }?.setExecutable(true)
        return result
    }

    private suspend fun runShell(cmd: String): String = withContext(Dispatchers.IO) {
        if (cmd.isBlank()) return@withContext "Usage: sh <command>"
        return@withContext try {
            val process = ProcessBuilder("sh", "-c", cmd)
                .directory(workDir)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText().take(4000)
            val code = process.waitFor()
            if (output.isBlank()) "Exit code: $code" else "$output\n(exit $code)"
        } catch (e: Exception) {
            "sh error: ${e.message}"
        }
    }
}
