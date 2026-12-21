package com.miniterm.app

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.javascript.Context as RhinoContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

enum class LineSeverity { CMD, SAFE, RISK, WARN, INFO }

data class LogLine(val text: String, val severity: LineSeverity)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CmdWindowScreen() }
    }
}

@Composable
fun CmdWindowScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var siteInput by remember { mutableStateOf("https://google.com") }
    var packageInput by remember { mutableStateOf("com.miniterm.app") }
    var commandInput by remember { mutableStateOf("") }

    val outputLines = remember {
        mutableStateListOf(
            LogLine("Microsoft Windows [Version 10.0.19045] - MiniTerm CMD v1.3", LineSeverity.INFO),
            LogLine("(c) Security Audit Engine. Use 'audit-all' for full scan or 'help'.", LineSeverity.INFO),
            LogLine("==================================================================", LineSeverity.INFO)
        )
    }

    LaunchedEffect(outputLines.size) {
        if (outputLines.isNotEmpty()) {
            listState.animateScrollToItem(outputLines.size - 1)
        }
    }

    fun runCommand(rawCmd: String) {
        val cmd = rawCmd.trim()
        if (cmd.isEmpty()) return
        outputLines.add(LogLine("C:\\MiniTerm> $cmd", LineSeverity.CMD))
        commandInput = ""
        scope.launch {
            val lines = executeCmd(context, cmd, outputLines)
            if (lines.size == 1 && lines[0].text == "__CLEAR__") {
                outputLines.clear()
            } else {
                outputLines.addAll(lines)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C0C0C))
    ) {
        // شريط عنوان يشبه نافذة CMD في Windows 10
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F1F1F))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "C:\\Windows\\System32\\cmd.exe - MiniTerm",
                color = Color(0xFFCCCCCC),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(10.dp).background(Color(0xFF7EE787)))
                Box(modifier = Modifier.size(10.dp).background(Color(0xFFF2CC60)))
                Box(modifier = Modifier.size(10.dp).background(Color(0xFFFF6B6B)))
            }
        }

        // خانة فحص المواقع عبر الإنترنت مباشرة
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141414))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BasicTextField(
                    value = siteInput,
                    onValueChange = { siteInput = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    cursorBrush = SolidColor(Color(0xFF7EE787)),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, Color(0xFF3A3A3A))
                        .background(Color(0xFF0C0C0C))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Button(
                    onClick = { runCommand("scan-site ${siteInput.trim()}") },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0078D4))
                ) {
                    Text("فحص موقع", fontSize = 11.sp, maxLines = 1)
                }
            }
        }

        // شريط أزرار القراءة الشاملة والأدوات
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(Color(0xFF141414))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CmdChip("قراءة شاملة", Color(0xFF1F6FEB)) { runCommand("audit-all ${siteInput.trim()}") }
            CmdChip("الهاتف", Color(0xFF2B2B2B)) { runCommand("audit-phone") }
            CmdChip("الشبكة", Color(0xFF2B2B2B)) { runCommand("audit-net ${siteInput.trim()}") }
            CmdChip("التطبيقات", Color(0xFF2B2B2B)) { runCommand("audit-apps") }
            CmdChip("صلاحيات", Color(0xFF2B2B2B)) { runCommand("perms ${packageInput.trim()}") }
            CmdChip("حفظ", Color(0xFF6E40C9)) { runCommand("save-report") }
            CmdChip("نسخ", Color(0xFF2B2B2B)) {
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("MiniTerm CMD", outputLines.joinToString("\n") { it.text }))
                outputLines.add(LogLine("[SAFE] تم نسخ التقرير إلى الحافظة.", LineSeverity.SAFE))
            }
            CmdChip("Termux", Color(0xFF238636)) {
                val ok = openTermux(context)
                outputLines.add(
                    if (ok) LogLine("[SAFE] تم فتح Termux.", LineSeverity.SAFE)
                    else LogLine("[RISK] Termux غير مثبت (com.termux).", LineSeverity.RISK)
                )
            }
        }

        // شاشة المخرجات الملوّنة
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            items(outputLines) { line ->
                val color = when (line.severity) {
                    LineSeverity.CMD -> Color(0xFF58A6FF)
                    LineSeverity.SAFE -> Color(0xFF7EE787)
                    LineSeverity.RISK -> Color(0xFFFF6B6B)
                    LineSeverity.WARN -> Color(0xFFF2CC60)
                    LineSeverity.INFO -> Color(0xFFCCCCCC)
                }
                Text(
                    text = line.text,
                    color = color,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 1.5.dp)
                )
            }
        }

        HorizontalDivider(color = Color(0xFF2B2B2B), thickness = 1.dp)

        // سطر أوامر CMD السفلي
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0C0C0C))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "C:\\MiniTerm> ",
                    color = Color(0xFFCCCCCC),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
                BasicTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    cursorBrush = SolidColor(Color(0xFF7EE787)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { runCommand(commandInput) }),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { runCommand(commandInput) }) {
                    Text("RUN", color = Color(0xFF7EE787), fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
fun CmdChip(label: String, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color)
    ) {
        Text(label, fontSize = 11.sp, maxLines = 1)
    }
}

fun openTermux(context: Context): Boolean {
    val intent = context.packageManager.getLaunchIntentForPackage("com.termux") ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    return true
}

suspend fun executeCmd(
    context: Context,
    input: String,
    history: List<LogLine>
): List<LogLine> = withContext(Dispatchers.IO) {
    val parts = input.split(" ", limit = 2)
    val cmd = parts[0].lowercase()
    val arg = if (parts.size > 1) parts[1].trim() else ""

    return@withContext try {
        when (cmd) {
            "help" -> listOf(
                LogLine("audit-all [url] | scan-site <url> | audit-phone | audit-net [host]", LineSeverity.INFO),
                LogLine("audit-apps | perms <pkg> | js <code> | sh <cmd> | save-report | cls", LineSeverity.INFO)
            )
            "cls", "clear" -> listOf(LogLine("__CLEAR__", LineSeverity.INFO))
            "audit-all" -> buildFullAudit(context, arg.ifBlank { "https://google.com" })
            "scan-site" -> auditWebsiteColored(arg.ifBlank { "https://google.com" })
            "audit-phone" -> auditPhoneColored(context)
            "audit-net" -> auditNetworkColored(context, arg.ifBlank { "google.com" })
            "audit-apps" -> auditAppsColored(context)
            "perms" -> inspectPermissionsColored(context, arg.ifBlank { "com.miniterm.app" })
            "save-report" -> listOf(saveReport(context, history))
            "js" -> listOf(runJavaScript(arg))
            "sh" -> listOf(LogLine(runShell(arg), LineSeverity.INFO))
            else -> listOf(LogLine(runShell(input), LineSeverity.INFO))
        }
    } catch (e: Exception) {
        listOf(LogLine("[RISK] خطأ: ${e.message}", LineSeverity.RISK))
    }
}

fun buildFullAudit(context: Context, site: String): List<LogLine> {
    val res = mutableListOf<LogLine>()
    res.add(LogLine("=== [FULL SECURITY REPORT] ===", LineSeverity.INFO))
    res.addAll(auditPhoneColored(context))
    res.addAll(auditNetworkColored(context, site))
    res.addAll(auditWebsiteColored(site))
    res.addAll(auditAppsColored(context))
    return res
}

fun auditPhoneColored(context: Context): List<LogLine> {
    val adb = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
    val dev = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    val suFound = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/local/bin/su").any { File(it).exists() }
    val testKeys = Build.TAGS?.contains("test-keys") == true
    val selinux = readSelinuxStatus()
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mem)
    val stat = StatFs(Environment.getDataDirectory().path)
    val bat = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val lvl = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1

    val out = mutableListOf<LogLine>()
    out.add(LogLine("[PHONE] ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} | Patch ${Build.VERSION.SECURITY_PATCH}", LineSeverity.INFO))
    out.add(LogLine("[PHONE] RAM ${mem.availMem / 1048576}/${mem.totalMem / 1048576}MB | Storage ${(stat.availableBlocksLong * stat.blockSizeLong) / 1073741824}/${(stat.blockCountLong * stat.blockSizeLong) / 1073741824}GB | Battery $lvl%", LineSeverity.INFO))
    out.add(if (suFound || testKeys) LogLine("[RISK] مؤشرات Root/Test-Keys مكتشفة", LineSeverity.RISK) else LogLine("[SAFE] لا توجد مؤشرات Root أو Test-Keys", LineSeverity.SAFE))
    out.add(if (adb) LogLine("[RISK] تصحيح ADB مفعل", LineSeverity.RISK) else LogLine("[SAFE] ADB متوقف", LineSeverity.SAFE))
    out.add(if (dev) LogLine("[RISK] خيارات المطور مفعلة (يُفضل إغلاقها)", LineSeverity.RISK) else LogLine("[SAFE] خيارات المطور متوقفة", LineSeverity.SAFE))
    out.add(
        when {
            selinux.equals("Permissive", true) -> LogLine("[RISK] SELinux في وضع Permissive", LineSeverity.RISK)
            selinux.startsWith("Enforcing", true) -> LogLine("[SAFE] SELinux: $selinux", LineSeverity.SAFE)
            else -> LogLine("[WARN] SELinux: $selinux", LineSeverity.WARN)
        }
    )
    return out
}

fun auditNetworkColored(context: Context, rawHost: String): List<LogLine> {
    val host = rawHost.removePrefix("https://").removePrefix("http://").substringBefore("/")
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val net = cm.activeNetwork
    val caps = net?.let { cm.getNetworkCapabilities(it) }
    val type = when {
        caps == null -> "Offline"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
        else -> "Connected"
    }
    val localIps = try {
        Collections.list(NetworkInterface.getNetworkInterfaces())
            .flatMap { Collections.list(it.inetAddresses) }
            .filter { !it.isLoopbackAddress && it.hostAddress?.contains(':') == false }
            .mapNotNull { it.hostAddress }
    } catch (_: Exception) { emptyList() }

    val dnsIps = try { InetAddress.getAllByName(host).mapNotNull { it.hostAddress } } catch (_: Exception) { emptyList() }
    val openPorts = listOf(21, 22, 53, 80, 443, 8080, 8443).filter { p ->
        try { Socket().use { it.connect(InetSocketAddress(host, p), 1200) }; true } catch (_: Exception) { false }
    }

    val out = mutableListOf<LogLine>()
    out.add(if (caps == null) LogLine("[RISK] لا يوجد اتصال بالشبكة", LineSeverity.RISK) else LogLine("[SAFE] الشبكة متصلة ($type) | Local IP: ${localIps.joinToString(", ").ifEmpty { "N/A" }}", LineSeverity.SAFE))
    out.add(if (dnsIps.isEmpty()) LogLine("[RISK] فشل حل DNS للنطاق $host", LineSeverity.RISK) else LogLine("[SAFE] DNS ($host): ${dnsIps.joinToString(", ")}", LineSeverity.SAFE))
    val riskyPorts = openPorts.filter { it == 21 || it == 23 }
    if (riskyPorts.isNotEmpty()) {
        out.add(LogLine("[RISK] منافذ غير مشفرة مفتوحة: ${riskyPorts.joinToString(", ")}", LineSeverity.RISK))
    } else {
        out.add(LogLine("[SAFE] المنافذ المفتوحة: ${if (openPorts.isEmpty()) "None" else openPorts.joinToString(", ")}", LineSeverity.SAFE))
    }
    return out
}

fun auditWebsiteColored(raw: String): List<LogLine> {
    val trimmed = raw.trim()
    val host = trimmed.removePrefix("https://").removePrefix("http://").substringBefore("/")
    val urlStr = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$host"
    val out = mutableListOf<LogLine>()

    return try {
        val start = System.currentTimeMillis()
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 6000
        conn.instanceFollowRedirects = false
        conn.requestMethod = "GET"
        val code = conn.responseCode
        val ms = System.currentTimeMillis() - start

        val server = conn.getHeaderField("Server") ?: "Unknown"
        val powered = conn.getHeaderField("X-Powered-By")
        val hsts = conn.getHeaderField("Strict-Transport-Security")
        val csp = conn.getHeaderField("Content-Security-Policy")
        val xfo = conn.getHeaderField("X-Frame-Options")
        val xcto = conn.getHeaderField("X-Content-Type-Options")
        val loc = conn.getHeaderField("Location")
        conn.disconnect()

        out.add(LogLine("[WEB] $urlStr | HTTP $code (${ms}ms) | Server: $server", LineSeverity.INFO))
        out.add(if (urlStr.startsWith("https://")) LogLine("[SAFE] HTTPS مفعل", LineSeverity.SAFE) else LogLine("[RISK] الموقع لا يستخدم HTTPS", LineSeverity.RISK))
        if (loc != null) out.add(LogLine("[WARN] Redirect -> $loc", LineSeverity.WARN))
        if (powered != null) out.add(LogLine("[RISK] كشف تقنية الخادم X-Powered-By: $powered", LineSeverity.RISK)) else out.add(LogLine("[SAFE] إخفاء X-Powered-By", LineSeverity.SAFE))

        val missing = mutableListOf<String>()
        if (hsts == null) missing.add("HSTS")
        if (csp == null) missing.add("CSP")
        if (xfo == null) missing.add("X-Frame-Options")
        if (xcto == null) missing.add("X-Content-Type-Options")

        if (missing.isEmpty()) {
            out.add(LogLine("[SAFE] جميع رؤوس الأمان الأساسية موجودة", LineSeverity.SAFE))
        } else {
            out.add(LogLine("[RISK] رؤوس أمان ناقصة: ${missing.joinToString(", ")}", LineSeverity.RISK))
        }
        out
    } catch (e: Exception) {
        listOf(LogLine("[RISK] فشل فحص الموقع $urlStr: ${e.message}", LineSeverity.RISK))
    }
}

fun auditAppsColored(context: Context): List<LogLine> {
    val pm = context.packageManager
    val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
    val debuggable = mutableListOf<String>()
    val exportedList = mutableListOf<String>()

    for (app in apps) {
        if ((app.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
        if ((app.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) debuggable.add(app.packageName)
        try {
            val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES)
            val expCount = pkgInfo.activities?.count { it.exported } ?: 0
            if (expCount > 0) exportedList.add("${app.packageName}($expCount)")
        } catch (_: Exception) {}
    }

    val out = mutableListOf<LogLine>()
    if (debuggable.isEmpty()) {
        out.add(LogLine("[SAFE] لا توجد تطبيقات Debuggable (0)", LineSeverity.SAFE))
    } else {
        out.add(LogLine("[RISK] تطبيقات Debuggable (${debuggable.size}): ${debuggable.joinToString(", ")}", LineSeverity.RISK))
    }

    if (exportedList.isEmpty()) {
        out.add(LogLine("[SAFE] لا توجد أنشطة مصدّرة Exported", LineSeverity.SAFE))
    } else {
        out.add(LogLine("[WARN] Exported Activities (${exportedList.size}): ${exportedList.take(12).joinToString(", ")}", LineSeverity.WARN))
    }
    return out
}

fun inspectPermissionsColored(context: Context, pkg: String): List<LogLine> {
    val info = context.packageManager.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
    val perms = info.requestedPermissions?.toList().orEmpty()
    if (perms.isEmpty()) return listOf(LogLine("[SAFE] $pkg لا يطلب صلاحيات إضافية.", LineSeverity.SAFE))
    val dangerous = setOf(
        "android.permission.READ_SMS", "android.permission.SEND_SMS",
        "android.permission.RECORD_AUDIO", "android.permission.CAMERA",
        "android.permission.ACCESS_FINE_LOCATION", "android.permission.READ_CONTACTS",
        "android.permission.QUERY_ALL_PACKAGES"
    )
    return perms.map { p ->
        if (p in dangerous) LogLine("[RISK] $p", LineSeverity.RISK)
        else LogLine("[SAFE] $p", LineSeverity.SAFE)
    }
}

fun readSelinuxStatus(): String {
    return try {
        val f = File("/sys/fs/selinux/enforce")
        if (f.exists() && f.canRead()) {
            when (f.readText().trim()) {
                "1" -> "Enforcing"
                "0" -> "Permissive"
                else -> "Unknown"
            }
        } else {
            val out = runShell("getenforce").trim()
            if (out.contains("Permission denied", true) || out.contains("Couldn't", true)) "Restricted (Android 15)" else out
        }
    } catch (_: Exception) { "Restricted" }
}

fun saveReport(context: Context, history: List<LogLine>): LogLine {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir, "reports")
    dir.mkdirs()
    val file = File(dir, "miniterm_cmd_$stamp.txt")
    file.writeText(history.joinToString("\n") { it.text })
    return LogLine("[SAFE] Saved: ${file.absolutePath}", LineSeverity.SAFE)
}

fun runJavaScript(code: String): LogLine {
    if (code.isBlank()) return LogLine("[WARN] استخدم: js 2+2", LineSeverity.WARN)
    val rhino = RhinoContext.enter()
    rhino.optimizationLevel = -1
    return try {
        val scope = rhino.initStandardObjects()
        LogLine("[SAFE] JS => ${RhinoContext.toString(rhino.evaluateString(scope, code, "MiniTermJS", 1, null))}", LineSeverity.SAFE)
    } catch (e: Exception) {
        LogLine("[RISK] JS Error: ${e.message}", LineSeverity.RISK)
    } finally {
        RhinoContext.exit()
    }
}

fun runShell(command: String): String {
    if (command.isBlank()) return ""
    val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
    val out = BufferedReader(InputStreamReader(p.inputStream)).readText()
    val err = BufferedReader(InputStreamReader(p.errorStream)).readText()
    p.waitFor()
    return (out + err).trim().ifEmpty { "(تم التنفيذ)" }
}
