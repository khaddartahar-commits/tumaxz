package com.tumax.term

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections
import java.util.concurrent.TimeUnit

data class CmdResult(
    val lines: List<String>,
    val isError: Boolean = false,
    val clearScreen: Boolean = false
)

class ShellSession(private val context: Context) {
    var currentDir: File = File(context.filesDir, "tumax_home").apply {
        if (!exists()) mkdirs()
        File(this, "scripts").mkdirs()
        File(this, "bin").mkdirs()
        File(this, "downloads").mkdirs()
    }

    private val binDir: File get() = File(File(context.filesDir, "tumax_home"), "bin").apply { mkdirs() }
    private val downloadsDir: File get() = File(File(context.filesDir, "tumax_home"), "downloads").apply { mkdirs() }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val envVars: MutableMap<String, String> = mutableMapOf(
        "HOME" to currentDir.absolutePath,
        "TERM" to "tumax-256color",
        "SHELL" to "/system/bin/sh",
        "PATH" to "${binDir.absolutePath}:/system/bin:/system/xbin",
        "USER" to "tumax_user"
    )

    private var activeProcess: Process? = null

    fun cancelRunning() {
        activeProcess?.destroyForcibly()
        activeProcess = null
    }

    fun prompt(): String = "C:\\tumax${displayPath()}> "

    private fun displayPath(): String {
        val root = File(context.filesDir, "tumax_home").absolutePath
        val cur = currentDir.absolutePath
        return if (cur.startsWith(root)) {
            val sub = cur.removePrefix(root).replace('/', '\\')
            if (sub.isEmpty()) "" else sub
        } else {
            "\\ext" + cur.replace('/', '\\')
        }
    }

    fun execute(rawInput: String): CmdResult {
        val input = rawInput.trim()
        if (input.isEmpty()) return CmdResult(emptyList())

        if (input.contains("&&")) {
            val all = mutableListOf<String>()
            for (part in input.split("&&")) {
                val r = executeSingle(part.trim())
                if (r.clearScreen) return r
                all.addAll(r.lines)
                if (r.isError) return CmdResult(all, isError = true)
            }
            return CmdResult(all)
        }
        return executeSingle(input)
    }

    private fun executeSingle(input: String): CmdResult {
        if (input.isEmpty()) return CmdResult(emptyList())
        val parts = splitArgs(input)
        val cmd = parts[0].lowercase()
        val args = parts.drop(1)

        return when (cmd) {
            "cls", "clear" -> CmdResult(emptyList(), clearScreen = true)
            "ver" -> CmdResult(listOf("Microsoft Windows [Version 10.0.19045.5011] - tumax Shell 1.2"))
            "help", "/?" -> CmdResult(
                listOf(
                    "CMD Commands : dir, cd, type, echo, mkdir, del, copy, move, ver, set, ipconfig, ping, tasklist, systeminfo, cls",
                    "Launch/Apps  : open <app|package|url|file|wifi>, start <target>, apps [filter]",
                    "Web & Tools  : curl <url> [-o file], wget <url> [file], download <url> [file], install-tool <url> <name>, tools",
                    "Shell/Scripts: sh <cmd>, bash <script.sh>, run <file>, ps, env, whoami, uname, pwd, find <name>"
                )
            )
            "apps" -> listInstalledApps(args.joinToString(" "))
            "open", "start" -> handleOpen(args.joinToString(" "))
            "curl", "fetch" -> handleCurl(args)
            "wget", "download" -> handleDownload(args, toBin = false)
            "install-tool" -> handleDownload(args, toBin = true)
            "tools" -> handleListTools()
            "cd", "chdir" -> handleCd(args.joinToString(" "))
            "pwd" -> CmdResult(listOf(currentDir.absolutePath))
            "dir", "ls" -> handleDir(args.firstOrNull())
            "mkdir", "md" -> handleMkdir(args.firstOrNull())
            "del", "rm" -> handleDelete(args.firstOrNull())
            "type", "cat" -> handleType(args.firstOrNull())
            "copy", "cp" -> handleCopy(args)
            "move", "mv" -> handleMove(args)
            "echo" -> handleEcho(input)
            "set" -> handleSet(args.joinToString(" "))
            "env" -> CmdResult(envVars.entries.sortedBy { it.key }.map { "${it.key}=${it.value}" })
            "whoami" -> CmdResult(listOf(envVars["USER"] ?: "tumax_user"))
            "uname" -> runNative("uname -a")
            "ps", "tasklist" -> runNative("ps -A 2>/dev/null || ps")
            "systeminfo" -> CmdResult(
                listOf(
                    "Host Name:         ${Build.MANUFACTURER} ${Build.MODEL}",
                    "OS Name:           Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    "Security Patch:    ${Build.VERSION.SECURITY_PATCH}",
                    "System Type:       ${Build.SUPPORTED_ABIS.joinToString(", ")}",
                    "Work Directory:    ${currentDir.absolutePath}",
                    "Downloads Dir:     ${downloadsDir.absolutePath}",
                    "Tools (bin) Dir:   ${binDir.absolutePath}"
                )
            )
            "ipconfig" -> CmdResult(collectIpConfig())
            "ping" -> handlePing(args.firstOrNull())
            "find" -> handleFind(args.firstOrNull())
            "sh", "bash" -> {
                val scriptCmd = input.removePrefix(parts[0]).trim()
                if (scriptCmd.isEmpty()) CmdResult(listOf("The syntax of the command is incorrect."), isError = true)
                else runNative(scriptCmd)
            }
            "run" -> {
                val target = args.firstOrNull() ?: return CmdResult(listOf("Usage: run <script.sh>"), isError = true)
                val file = resolveAnyFile(target)
                if (!file.exists()) CmdResult(listOf("File not found: $target"), isError = true)
                else runNative("sh '${file.absolutePath}'")
            }
            else -> {
                val localScript = resolveAnyFile(parts[0])
                if (localScript.exists() && localScript.isFile) {
                    val tail = args.joinToString(" ") { "'$it'" }
                    runNative("sh '${localScript.absolutePath}' $tail")
                } else {
                    runNative(input)
                }
            }
        }
    }

    private fun normalizeUrl(raw: String): String {
        val t = raw.trim()
        return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
    }

    private fun handleCurl(args: List<String>): CmdResult {
        if (args.isEmpty()) return CmdResult(listOf("Usage: curl <url> [-o filename]"), isError = true)
        val url = normalizeUrl(args[0])
        val outIdx = args.indexOf("-o")
        val outName = if (outIdx != -1 && outIdx + 1 < args.size) args[outIdx + 1] else null

        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "tumax/1.2.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return CmdResult(listOf("HTTP ${resp.code} ${resp.message} -> $url"), isError = true)
                }
                val bodyBytes = resp.body?.bytes() ?: ByteArray(0)
                if (outName != null) {
                    val target = resolveFile(outName)
                    target.parentFile?.mkdirs()
                    target.writeBytes(bodyBytes)
                    CmdResult(listOf("Saved ${bodyBytes.size} bytes to ${target.absolutePath}"))
                } else {
                    val text = bodyBytes.toString(Charsets.UTF_8)
                    val lines = text.lines().take(200)
                    CmdResult(lines + if (text.lines().size > 200) listOf("... (truncated)") else emptyList())
                }
            }
        } catch (e: Exception) {
            CmdResult(listOf("curl failed: ${e.message}"), isError = true)
        }
    }

    private fun handleDownload(args: List<String>, toBin: Boolean): CmdResult {
        if (args.isEmpty()) {
            val usage = if (toBin) "Usage: install-tool <url> <tool_name>" else "Usage: wget <url> [filename]"
            return CmdResult(listOf(usage), isError = true)
        }
        val url = normalizeUrl(args[0])
        val guessedName = url.substringBefore("?").substringAfterLast('/').ifBlank {
            if (toBin) "tool.sh" else "download.bin"
        }
        val fileName = args.getOrNull(1)?.ifBlank { guessedName } ?: guessedName
        val targetDir = if (toBin) binDir else downloadsDir
        val targetFile = File(targetDir, fileName)

        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "tumax/1.2.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return CmdResult(listOf("Download failed: HTTP ${resp.code} ${resp.message}"), isError = true)
                }
                val body = resp.body ?: return CmdResult(listOf("Empty response body"), isError = true)
                targetFile.outputStream().use { out ->
                    body.byteStream().copyTo(out)
                }
                if (toBin) {
                    targetFile.setExecutable(true)
                    CmdResult(
                        listOf(
                            "Installed tool: ${targetFile.name} (${targetFile.length()} bytes)",
                            "Path: ${targetFile.absolutePath}",
                            "Run it with: ${targetFile.name} or run ${targetFile.name}"
                        )
                    )
                } else {
                    CmdResult(
                        listOf(
                            "Downloaded: ${targetFile.name} (${targetFile.length()} bytes)",
                            "Path: ${targetFile.absolutePath}",
                            "Open it with: open ${targetFile.name}"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            CmdResult(listOf("Download error: ${e.message}"), isError = true)
        }
    }

    private fun handleListTools(): CmdResult {
        val tools = binDir.listFiles()?.sortedBy { it.name.lowercase() }.orEmpty()
        val dls = downloadsDir.listFiles()?.sortedBy { it.name.lowercase() }.orEmpty()
        val out = mutableListOf<String>()
        out.add("=== Installed Tools (bin/) ===")
        if (tools.isEmpty()) out.add("  (none) -> use: install-tool <url> <name>")
        else tools.forEach { out.add("  ${it.name} (${it.length()} bytes)") }
        out.add("=== Downloads (downloads/) ===")
        if (dls.isEmpty()) out.add("  (none) -> use: wget <url>")
        else dls.forEach { out.add("  ${it.name} (${it.length()} bytes)") }
        return CmdResult(out)
    }

    private fun listInstalledApps(filter: String): CmdResult {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(mainIntent, 0)
        val entries = activities
            .map { ri -> "${ri.loadLabel(pm)}  [${ri.activityInfo.packageName}]" }
            .distinct()
            .filter { filter.isBlank() || it.contains(filter, ignoreCase = true) }
            .sortedBy { it.lowercase() }

        return if (entries.isEmpty()) {
            CmdResult(listOf("No launchable apps found matching '$filter'."))
        } else {
            CmdResult(entries.take(250))
        }
    }

    private fun handleOpen(target: String): CmdResult {
        val raw = target.trim()
        if (raw.isEmpty()) {
            return CmdResult(listOf("Usage: open <app | package | url | file | settings>"), isError = true)
        }
        val lower = raw.lowercase()

        val settingsMap = mapOf(
            "settings" to Settings.ACTION_SETTINGS,
            "wifi" to Settings.ACTION_WIFI_SETTINGS,
            "bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
            "developer" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
            "apps-settings" to Settings.ACTION_APPLICATION_SETTINGS,
            "battery" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
            "display" to Settings.ACTION_DISPLAY_SETTINGS,
            "security" to Settings.ACTION_SECURITY_SETTINGS
        )
        settingsMap[lower]?.let { action ->
            return startIntent(Intent(action), "Opened settings: $lower")
        }

        if (raw.contains("://") || lower.startsWith("mailto:") || lower.startsWith("tel:")) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(raw))
            return startIntent(intent, "Opened URI: $raw")
        }

        val localFile = resolveAnyFile(raw)
        if (localFile.exists() && localFile.isFile) {
            return openLocalFile(localFile)
        }

        val aliases = mapOf(
            "facebook" to "com.facebook.katana",
            "fb" to "com.facebook.katana",
            "fb-lite" to "com.facebook.lite",
            "messenger" to "com.facebook.orca",
            "instagram" to "com.instagram.android",
            "whatsapp" to "com.whatsapp",
            "telegram" to "org.telegram.messenger",
            "youtube" to "com.google.android.youtube",
            "tiktok" to "com.zhiliaoapp.musically",
            "chrome" to "com.android.chrome",
            "files" to "com.android.documentsui"
        )
        val pkgCandidate = aliases[lower] ?: raw

        val pm = context.packageManager
        pm.getLaunchIntentForPackage(pkgCandidate)?.let { launchIntent ->
            return startIntent(launchIntent, "Launched package: $pkgCandidate")
        }

        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val match = pm.queryIntentActivities(mainIntent, 0).firstOrNull { ri ->
            val label = ri.loadLabel(pm).toString()
            val pkg = ri.activityInfo.packageName
            label.equals(raw, ignoreCase = true) ||
                label.contains(raw, ignoreCase = true) ||
                pkg.equals(raw, ignoreCase = true) ||
                pkg.contains(raw, ignoreCase = true)
        }
        if (match != null) {
            val pkg = match.activityInfo.packageName
            val launch = pm.getLaunchIntentForPackage(pkg)
                ?: Intent(Intent.ACTION_MAIN).setClassName(pkg, match.activityInfo.name)
            return startIntent(launch, "Launched: ${match.loadLabel(pm)} ($pkg)")
        }

        if (raw.contains(".") && !raw.contains("/")) {
            val urlIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://$raw"))
            return startIntent(urlIntent, "Opened web: https://$raw")
        }

        return CmdResult(listOf("Target not found: $raw (use 'apps' or 'tools')"), isError = true)
    }

    private fun openLocalFile(file: File): CmdResult {
        return try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val ext = file.extension.lowercase()
            val mime = when (ext) {
                "txt", "log", "sh", "cmd", "json", "py" -> "text/plain"
                "pdf" -> "application/pdf"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "mp4" -> "video/mp4"
                "apk" -> "application/vnd.android.package-archive"
                else -> "*/*"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startIntent(intent, "Opened file: ${file.name}")
        } catch (e: Exception) {
            CmdResult(listOf("Failed to open file ${file.name}: ${e.message}"), isError = true)
        }
    }

    private fun startIntent(intent: Intent, successMsg: String): CmdResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            CmdResult(listOf(successMsg))
        } catch (e: Exception) {
            CmdResult(listOf("Intent failed: ${e.message}"), isError = true)
        }
    }

    private fun handleCd(target: String): CmdResult {
        if (target.isBlank() || target == "~" || target == "\\") {
            currentDir = File(context.filesDir, "tumax_home")
            return CmdResult(listOf(currentDir.absolutePath))
        }
        val next = resolveFile(target)
        if (!next.exists() || !next.isDirectory) {
            return CmdResult(listOf("The system cannot find the path specified: $target"), isError = true)
        }
        currentDir = next.canonicalFile
        return CmdResult(emptyList())
    }

    private fun handleDir(target: String?): CmdResult {
        val dir = if (target.isNullOrBlank()) currentDir else resolveFile(target)
        if (!dir.exists()) return CmdResult(listOf("File Not Found: $target"), isError = true)
        if (dir.isFile) return CmdResult(listOf("${dir.length()}  ${dir.name}"))
        val entries = dir.listFiles()?.sortedBy { it.name.lowercase() }.orEmpty()
        val lines = mutableListOf(" Directory of ${dir.absolutePath}", "")
        var filesCount = 0
        var dirsCount = 0
        for (f in entries) {
            if (f.isDirectory) {
                lines.add("    <DIR>          ${f.name}")
                dirsCount++
            } else {
                lines.add(String.format("%14d %s", f.length(), f.name))
                filesCount++
            }
        }
        lines.add("               $filesCount File(s), $dirsCount Dir(s)")
        return CmdResult(lines)
    }

    private fun handleMkdir(name: String?): CmdResult {
        if (name.isNullOrBlank()) return CmdResult(listOf("The syntax of the command is incorrect."), isError = true)
        val dir = resolveFile(name)
        return if (dir.mkdirs() || dir.exists()) CmdResult(listOf("Created: ${dir.absolutePath}"))
        else CmdResult(listOf("Failed to create directory: $name"), isError = true)
    }

    private fun handleDelete(name: String?): CmdResult {
        if (name.isNullOrBlank()) return CmdResult(listOf("The syntax of the command is incorrect."), isError = true)
        val f = resolveFile(name)
        if (!f.exists()) return CmdResult(listOf("Could Not Find ${f.name}"), isError = true)
        val ok = f.deleteRecursively()
        return if (ok) CmdResult(listOf("Deleted: ${f.name}")) else CmdResult(listOf("Access is denied: ${f.name}"), isError = true)
    }

    private fun handleType(name: String?): CmdResult {
        if (name.isNullOrBlank()) return CmdResult(listOf("The syntax of the command is incorrect."), isError = true)
        val f = resolveAnyFile(name)
        if (!f.exists() || f.isDirectory) return CmdResult(listOf("The system cannot find the file specified."), isError = true)
        return CmdResult(f.readText().lines().take(300))
    }

    private fun handleCopy(args: List<String>): CmdResult {
        if (args.size < 2) return CmdResult(listOf("Usage: copy <src> <dst>"), isError = true)
        val src = resolveAnyFile(args[0])
        val dst = resolveFile(args[1])
        if (!src.exists()) return CmdResult(listOf("File not found: ${args[0]}"), isError = true)
        val destFile = if (dst.isDirectory) File(dst, src.name) else dst
        src.copyTo(destFile, overwrite = true)
        return CmdResult(listOf("        1 file(s) copied."))
    }

    private fun handleMove(args: List<String>): CmdResult {
        if (args.size < 2) return CmdResult(listOf("Usage: move <src> <dst>"), isError = true)
        val src = resolveAnyFile(args[0])
        val dst = resolveFile(args[1])
        if (!src.exists()) return CmdResult(listOf("File not found: ${args[0]}"), isError = true)
        val destFile = if (dst.isDirectory) File(dst, src.name) else dst
        src.copyTo(destFile, overwrite = true)
        src.deleteRecursively()
        return CmdResult(listOf("        1 file(s) moved."))
    }

    private fun handleEcho(raw: String): CmdResult {
        val body = raw.removePrefix("echo").trimStart()
        val redirectIdx = body.indexOf(">>")
        val singleIdx = if (redirectIdx == -1) body.indexOf('>') else -1

        if (redirectIdx != -1) {
            val content = expandEnv(body.substring(0, redirectIdx).trimEnd())
            val target = resolveFile(body.substring(redirectIdx + 2).trim())
            target.appendText(content + "\n")
            return CmdResult(emptyList())
        }
        if (singleIdx != -1) {
            val content = expandEnv(body.substring(0, singleIdx).trimEnd())
            val target = resolveFile(body.substring(singleIdx + 1).trim())
            target.writeText(content + "\n")
            return CmdResult(emptyList())
        }
        return CmdResult(listOf(expandEnv(body)))
    }

    private fun handleSet(expr: String): CmdResult {
        if (expr.isBlank()) {
            return CmdResult(envVars.entries.sortedBy { it.key }.map { "${it.key}=${it.value}" })
        }
        val eq = expr.indexOf('=')
        if (eq <= 0) return CmdResult(listOf("Environment variable not defined."), isError = true)
        val k = expr.substring(0, eq).trim()
        val v = expr.substring(eq + 1).trim()
        envVars[k] = v
        return CmdResult(emptyList())
    }

    private fun handlePing(host: String?): CmdResult {
        val target = host?.trim().orEmpty()
        if (target.isEmpty()) return CmdResult(listOf("Usage: ping <host>"), isError = true)
        val lines = mutableListOf<String>()
        val startAddr = try { InetAddress.getByName(target) } catch (e: Exception) {
            return CmdResult(listOf("Ping request could not find host $target (${e.message})."), isError = true)
        }
        lines.add("Pinging $target [${startAddr.hostAddress}] with 32 bytes of data:")
        repeat(4) { i ->
            val t0 = System.currentTimeMillis()
            val reachable = try { InetAddress.getByName(target).isReachable(2500) } catch (_: Exception) { false }
            val elapsed = System.currentTimeMillis() - t0
            if (reachable) lines.add("Reply from ${startAddr.hostAddress}: seq=$i time=${elapsed}ms")
            else lines.add("Request timed out. (seq=$i)")
        }
        return CmdResult(lines)
    }

    private fun handleFind(query: String?): CmdResult {
        val q = query?.trim().orEmpty()
        if (q.isEmpty()) return CmdResult(listOf("Usage: find <name>"), isError = true)
        val matches = currentDir.walkTopDown()
            .filter { it.name.contains(q, ignoreCase = true) }
            .take(100)
            .map { it.absolutePath }
            .toList()
        return CmdResult(if (matches.isEmpty()) listOf("No matches found.") else matches)
    }

    private fun collectIpConfig(): List<String> {
        val out = mutableListOf("tumax IP Configuration", "")
        try {
            val nis = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (ni in nis) {
                if (!ni.isUp) continue
                val addrs = Collections.list(ni.inetAddresses).mapNotNull { it.hostAddress }
                if (addrs.isEmpty()) continue
                out.add("Adapter ${ni.name}:")
                addrs.take(3).forEach { out.add("   IP Address . . . . . . . . . . : $it") }
            }
        } catch (e: Exception) {
            out.add("Error reading interfaces: ${e.message}")
        }
        return out
    }

    private fun runNative(command: String): CmdResult {
        return try {
            val pb = ProcessBuilder("sh", "-c", expandEnv(command))
            pb.directory(currentDir)
            pb.redirectErrorStream(true)
            pb.environment().putAll(envVars)
            val proc = pb.start()
            activeProcess = proc
            val lines = mutableListOf<String>()
            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    lines.add(line!!)
                    if (lines.size >= 500) {
                        lines.add("... (output truncated at 500 lines)")
                        break
                    }
                }
            }
            val code = proc.waitFor()
            activeProcess = null
            if (lines.isEmpty() && code != 0) lines.add("Process exited with code $code")
            CmdResult(lines, isError = code != 0)
        } catch (e: Exception) {
            activeProcess = null
            CmdResult(listOf("Execution failed: ${e.message}"), isError = true)
        }
    }

    private fun resolveFile(path: String): File {
        val normalized = path.replace('\\', '/')
        val f = File(normalized)
        return if (f.isAbsolute) f else File(currentDir, normalized)
    }

    private fun resolveAnyFile(path: String): File {
        val direct = resolveFile(path)
        if (direct.exists()) return direct
        val inBin = File(binDir, path)
        if (inBin.exists()) return inBin
        val inDownloads = File(downloadsDir, path)
        if (inDownloads.exists()) return inDownloads
        return direct
    }

    private fun expandEnv(text: String): String {
        var res = text
        for ((k, v) in envVars) {
            res = res.replace("%$k%", v).replace("\$$k", v)
        }
        return res
    }

    private fun splitArgs(input: String): List<String> {
        val args = mutableListOf<String>()
        val cur = StringBuilder()
        var quote: Char? = null
        for (ch in input) {
            when {
                quote != null && ch == quote -> quote = null
                quote == null && (ch == '"' || ch == '\'') -> quote = ch
                quote == null && ch.isWhitespace() -> {
                    if (cur.isNotEmpty()) {
                        args.add(cur.toString())
                        cur.clear()
                    }
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) args.add(cur.toString())
        return args
    }
}
