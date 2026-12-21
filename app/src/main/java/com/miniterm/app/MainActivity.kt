package com.miniterm.app

import android.app.ActivityManager
import android.app.KeyguardManager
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
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.mozilla.javascript.Context as RhinoContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

enum class LineSeverity { CMD, SAFE, RISK, WARN, INFO }
data class LogLine(val text: String, val severity: LineSeverity)

private val httpClient = OkHttpClient.Builder()
    .connectTimeout(7, TimeUnit.SECONDS)
    .readTimeout(8, TimeUnit.SECONDS)
    .followRedirects(false)
    .build()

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
            LogLine("Microsoft Windows [Version 10.0.19045] - MiniTerm CMD Pro v1.4", LineSeverity.INFO),
            LogLine("Deep Audit + DoH DNS + TLS Cert + Component Inspector.", LineSeverity.INFO),
            LogLine("======================================================================", LineSeverity.INFO)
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F1F1F))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "C:\\Windows\\System32\\cmd.exe - MiniTerm Pro",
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
                    onClick = { runCommand("deep-web ${siteInput.trim()}") },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0078D4))
                ) {
                    Text("فحص عميق", fontSize = 11.sp, maxLines = 1)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(Color(0xFF141414))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CmdChip("فحص شامل عميق", Color(0xFF1F6FEB)) { runCommand("deep-all ${siteInput.trim()}") }
            CmdChip("هاتف عميق", Color(0xFF2B2B2B)) { runCommand("deep-phone") }
            CmdChip("شبكة عميقة", Color(0xFF2B2B2B)) { runCommand("deep-net ${siteInput.trim()}") }
            CmdChip("DoH DNS", Color(0xFF2B2B2B)) { runCommand("doh ${siteInput.trim()}") }
            CmdChip("TLS Cert", Color(0xFF2B2B2B)) { runCommand("tls-cert ${siteInput.trim()}") }
            CmdChip("منافذ موسعة", Color(0xFF2B2B2B)) { runCommand("ports-deep ${siteInput.trim()}") }
            CmdChip("تطبيق عميق", Color(0xFF2B2B2B)) { runCommand("deep-app ${packageInput.trim()}") }
            CmdChip("حفظ", Color(0xFF6E40C9)) { runCommand("save-report") }
            CmdChip("نسخ", Color(0xFF2B2B2B)) {
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("MiniTerm Pro", outputLines.joinToString("\n") { it.text }))
                outputLines.add(LogLine("[SAFE] تم نسخ التقرير.", LineSeverity.SAFE))
            }
            CmdChip("Termux", Color(0xFF238636)) {
                val ok = openTermux(context)
                outputLines.add(
                    if (ok) LogLine("[SAFE] تم فتح Termux.", LineSeverity.SAFE)
                    else LogLine("[RISK] Termux غير مثبت (com.termux).", LineSeverity.RISK)
                )
            }
        }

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
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(vertical = 1.5.dp)
                )
            }
        }

        HorizontalDivider(color = Color(0xFF2B2B2B), thickness = 1.dp)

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

fun normalizeHost(raw: String): String =
    raw.trim().removePrefix("https://").removePrefix("http://").substringBefore("/").substringBefore(":")

fun normalizeUrl(raw: String): String {
    val t = raw.trim()
    return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://${normalizeHost(t)}"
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
                LogLine("deep-all [url] | deep-web <url> | deep-phone | deep-net [host]", LineSeverity.INFO),
                LogLine("doh <host> | tls-cert <host> | ports-deep <host> | deep-app <pkg>", LineSeverity.INFO),
                LogLine("js <code> | sh <cmd> | save-report | cls", LineSeverity.INFO)
            )
            "cls", "clear" -> listOf(LogLine("__CLEAR__", LineSeverity.INFO))
            "deep-all" -> {
                val target = arg.ifBlank { "https://google.com" }
                buildList {
                    add(LogLine("=== [DEEP AUDIT REPORT: $target] ===", LineSeverity.INFO))
                    addAll(deepPhone(context))
                    addAll(deepNetwork(context, target))
                    addAll(deepWebsite(target))
                    addAll(deepAppsSummary(context))
                }
            }
            "deep-phone" -> deepPhone(context)
            "deep-net" -> deepNetwork(context, arg.ifBlank { "google.com" })
            "doh" -> queryDohDns(normalizeHost(arg.ifBlank { "google.com" }))
            "tls-cert" -> inspectTlsCert(normalizeHost(arg.ifBlank { "google.com" }))
            "ports-deep" -> scanPortsExtended(normalizeHost(arg.ifBlank { "google.com" }))
            "deep-web" -> deepWebsite(arg.ifBlank { "https://google.com" })
            "deep-app" -> deepApp(context, arg.ifBlank { "com.miniterm.app" })
            "save-report" -> listOf(saveReport(context, history))
            "js" -> listOf(runJavaScript(arg))
            "sh" -> listOf(LogLine(runShell(arg), LineSeverity.INFO))
            else -> listOf(LogLine(runShell(input), LineSeverity.INFO))
        }
    } catch (e: Exception) {
        listOf(LogLine("[RISK] خطأ: ${e.message}", LineSeverity.RISK))
    }
}

fun deepPhone(context: Context): List<LogLine> {
    val adb = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
    val dev = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    val suFound = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/local/bin/su", "/system/app/Superuser.apk").any { File(it).exists() }
    val testKeys = Build.TAGS?.contains("test-keys") == true
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    val deviceSecure = km.isDeviceSecure
    val abis = Build.SUPPORTED_ABIS.joinToString(", ")
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mem)
    val stat = StatFs(Environment.getDataDirectory().path)
    val bat = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val lvl = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1

    return listOf(
        LogLine("[PHONE] ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} | Patch ${Build.VERSION.SECURITY_PATCH} | ABI: $abis", LineSeverity.INFO),
        LogLine("[PHONE] RAM ${mem.availMem / 1048576}/${mem.totalMem / 1048576}MB | Storage ${(stat.availableBlocksLong * stat.blockSizeLong) / 1073741824}/${(stat.blockCountLong * stat.blockSizeLong) / 1073741824}GB | Bat $lvl%", LineSeverity.INFO),
        if (deviceSecure) LogLine("[SAFE] قفل الشاشة/التأمين مفعل", LineSeverity.SAFE) else LogLine("[RISK] الجهاز غير مؤمّن بقفل شاشة", LineSeverity.RISK),
        if (suFound || testKeys) LogLine("[RISK] مؤشرات Root/Test-Keys", LineSeverity.RISK) else LogLine("[SAFE] لا توجد مؤشرات Root أو Test-Keys", LineSeverity.SAFE),
        if (adb) LogLine("[RISK] ADB مفعل", LineSeverity.RISK) else LogLine("[SAFE] ADB متوقف", LineSeverity.SAFE),
        if (dev) LogLine("[RISK] خيارات المطور مفعلة", LineSeverity.RISK) else LogLine("[SAFE] خيارات المطور متوقفة", LineSeverity.SAFE),
        LogLine("[WARN] SELinux: ${readSelinuxStatus()}", LineSeverity.WARN)
    )
}

fun deepNetwork(context: Context, raw: String): List<LogLine> {
    val host = normalizeHost(raw)
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val type = when {
        caps == null -> "Offline"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
        else -> "Connected"
    }
    val interfacesInfo = try {
        Collections.list(NetworkInterface.getNetworkInterfaces())
            .filter { it.isUp && !it.isLoopback }
            .joinToString(" | ") { ni ->
                val ips = Collections.list(ni.inetAddresses).mapNotNull { it.hostAddress }.take(2).joinToString(",")
                "${ni.name}($ips)"
            }
    } catch (_: Exception) { "N/A" }

    val out = mutableListOf<LogLine>()
    out.add(if (caps == null) LogLine("[RISK] لا يوجد اتصال بالشبكة", LineSeverity.RISK) else LogLine("[SAFE] الشبكة: $type | Interfaces: $interfacesInfo", LineSeverity.SAFE))
    out.addAll(queryDohDns(host))
    out.addAll(scanPortsExtended(host))
    return out
}

fun queryDohDns(host: String): List<LogLine> {
    val out = mutableListOf<LogLine>()
    val endpoints = listOf(
        "Cloudflare" to "https://cloudflare-dns.com/dns-query?name=$host&type=A",
        "Google" to "https://dns.google/resolve?name=$host&type=A"
    )
    for ((name, url) in endpoints) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    out.add(LogLine("[WARN] DoH $name HTTP ${resp.code}", LineSeverity.WARN))
                    return@use
                }
                val body = resp.body?.string().orEmpty()
                val json = JsonParser.parseString(body).asJsonObject
                val answers = json.getAsJsonArray("Answer")
                val ips = answers?.mapNotNull { el ->
                    val obj = el.asJsonObject
                    if (obj.get("type")?.asInt == 1) obj.get("data")?.asString else null
                }.orEmpty()
                if (ips.isNotEmpty()) {
                    out.add(LogLine("[SAFE] DoH $name ($host): ${ips.distinct().joinToString(", ")}", LineSeverity.SAFE))
                } else {
                    out.add(LogLine("[WARN] DoH $name: لا توجد سجلات A", LineSeverity.WARN))
                }
            }
        } catch (e: Exception) {
            out.add(LogLine("[RISK] DoH $name فشل: ${e.message}", LineSeverity.RISK))
        }
    }
    return out
}

fun scanPortsExtended(host: String): List<LogLine> {
    val ports = listOf(21, 22, 23, 25, 53, 80, 110, 143, 443, 445, 3306, 3389, 5432, 8080, 8443)
    val open = ports.filter { p ->
        try { Socket().use { it.connect(InetSocketAddress(host, p), 1300) }; true } catch (_: Exception) { false }
    }
    val cleartext = open.filter { it in setOf(21, 23, 25, 80, 110, 143) }
    val out = mutableListOf<LogLine>()
    out.add(LogLine("[INFO] Ports ($host): ${if (open.isEmpty()) "None/Filtered" else open.joinToString(", ")}", LineSeverity.INFO))
    if (cleartext.isNotEmpty()) {
        out.add(LogLine("[RISK] منافذ غير مشفرة مفتوحة: ${cleartext.joinToString(", ")}", LineSeverity.RISK))
    }
    return out
}

fun inspectTlsCert(host: String): List<LogLine> {
    return try {
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        (factory.createSocket(host, 443) as SSLSocket).use { socket ->
            socket.soTimeout = 5000
            socket.startHandshake()
            val cert = socket.session.peerCertificates.firstOrNull() as? X509Certificate
                ?: return listOf(LogLine("[RISK] لا توجد شهادة X509", LineSeverity.RISK))
            val daysLeft = (cert.notAfter.time - System.currentTimeMillis()) / (1000 * 60 * 60 * 24)
            val issuer = cert.issuerX500Principal.name.take(60)
            val out = mutableListOf<LogLine>()
            out.add(LogLine("[INFO] TLS Protocol: ${socket.session.protocol} | Cipher: ${socket.session.cipherSuite}", LineSeverity.INFO))
            out.add(LogLine("[INFO] Issuer: $issuer", LineSeverity.INFO))
            if (daysLeft < 0) {
                out.add(LogLine("[RISK] شهادة TLS منتهية منذ ${-daysLeft} يوم!", LineSeverity.RISK))
            } else if (daysLeft < 15) {
                out.add(LogLine("[WARN] شهادة TLS تنتهي خلال $daysLeft يوم", LineSeverity.WARN))
            } else {
                out.add(LogLine("[SAFE] شهادة TLS صالحة (متبقي $daysLeft يوم)", LineSeverity.SAFE))
            }
            out
        }
    } catch (e: Exception) {
        listOf(LogLine("[RISK] فشل فحص TLS لـ $host: ${e.message}", LineSeverity.RISK))
    }
}

fun deepWebsite(raw: String): List<LogLine> {
    val out = mutableListOf<LogLine>()
    var currentUrl = normalizeUrl(raw)
    val host = normalizeHost(currentUrl)
    val chain = mutableListOf<String>()

    var lastHeaders = emptyMap<String, String>()
    var lastCode = -1
    var shouldStop = false

    for (hop in 0..5) {
        if (shouldStop) break
        try {
            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "MiniTermAudit/1.4")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                lastCode = resp.code
                lastHeaders = resp.headers.toMultimap().mapValues { it.value.joinToString("; ") }
                chain.add("$currentUrl -> $lastCode")
                val loc = resp.header("Location")
                if (lastCode in 300..399 && !loc.isNullOrBlank()) {
                    currentUrl = if (loc.startsWith("http")) loc else "https://$host${if (loc.startsWith("/")) loc else "/$loc"}"
                } else {
                    shouldStop = true
                }
            }
        } catch (e: Exception) {
            out.add(LogLine("[RISK] فشل تتبع $currentUrl: ${e.message}", LineSeverity.RISK))
            shouldStop = true
        }
    }

    out.add(LogLine("[WEB] Chain: ${chain.joinToString(" | ")}", LineSeverity.INFO))
    out.add(if (currentUrl.startsWith("https://")) LogLine("[SAFE] النهاية على HTTPS", LineSeverity.SAFE) else LogLine("[RISK] النهاية ليست HTTPS", LineSeverity.RISK))

    val server = lastHeaders.entries.firstOrNull { it.key.equals("Server", true) }?.value ?: "Hidden"
    val powered = lastHeaders.entries.firstOrNull { it.key.equals("X-Powered-By", true) }?.value
    out.add(LogLine("[INFO] Server: $server | Code: $lastCode", LineSeverity.INFO))
    if (powered != null) out.add(LogLine("[RISK] X-Powered-By مكشوف: $powered", LineSeverity.RISK)) else out.add(LogLine("[SAFE] إخفاء X-Powered-By", LineSeverity.SAFE))

    val required = listOf("Strict-Transport-Security", "Content-Security-Policy", "X-Frame-Options", "X-Content-Type-Options", "Referrer-Policy")
    val missing = required.filter { h -> lastHeaders.keys.none { it.equals(h, true) } }
    if (missing.isEmpty()) out.add(LogLine("[SAFE] جميع رؤوس الأمان متوفرة", LineSeverity.SAFE))
    else out.add(LogLine("[RISK] رؤوس ناقصة: ${missing.joinToString(", ")}", LineSeverity.RISK))

    for (path in listOf("/robots.txt", "/.well-known/security.txt", "/sitemap.xml")) {
        try {
            val r = Request.Builder().url("https://$host$path").build()
            httpClient.newCall(r).execute().use { resp ->
                val sev = if (path == "/.well-known/security.txt" && resp.code == 404) LineSeverity.WARN else LineSeverity.INFO
                out.add(LogLine("[PROBE] $path -> HTTP ${resp.code}", sev))
            }
        } catch (_: Exception) {}
    }

    out.addAll(inspectTlsCert(host))
    return out
}

fun deepAppsSummary(context: Context): List<LogLine> {
    val pm = context.packageManager
    val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
    val debuggable = mutableListOf<String>()
    val exportedServices = mutableListOf<String>()
    val exportedProviders = mutableListOf<String>()

    for (app in apps) {
        if ((app.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
        if ((app.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) debuggable.add(app.packageName)
        try {
            val pkg = pm.getPackageInfo(
                app.packageName,
                PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS
            )
            val svc = pkg.services?.count { it.exported } ?: 0
            val prv = pkg.providers?.count { it.exported } ?: 0
            if (svc > 0) exportedServices.add("${app.packageName}($svc)")
            if (prv > 0) exportedProviders.add("${app.packageName}($prv)")
        } catch (_: Exception) {}
    }

    return listOf(
        if (debuggable.isEmpty()) LogLine("[SAFE] Debuggable: 0", LineSeverity.SAFE)
        else LogLine("[RISK] Debuggable (${debuggable.size}): ${debuggable.joinToString(", ")}", LineSeverity.RISK),
        if (exportedProviders.isEmpty()) LogLine("[SAFE] Exported Providers: 0", LineSeverity.SAFE)
        else LogLine("[RISK] Exported Providers (${exportedProviders.size}): ${exportedProviders.take(8).joinToString(", ")}", LineSeverity.RISK),
        if (exportedServices.isEmpty()) LogLine("[SAFE] Exported Services: 0", LineSeverity.SAFE)
        else LogLine("[WARN] Exported Services (${exportedServices.size}): ${exportedServices.take(8).joinToString(", ")}", LineSeverity.WARN)
    )
}

fun deepApp(context: Context, pkgName: String): List<LogLine> {
    val pm = context.packageManager
    val appInfo = pm.getApplicationInfo(pkgName, 0)
    val pkgInfo = pm.getPackageInfo(
        pkgName,
        PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS
    )
    val apkSizeMb = String.format(Locale.US, "%.2f", File(appInfo.sourceDir).length() / (1024.0 * 1024.0))
    val debuggable = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val expAct = pkgInfo.activities?.count { it.exported } ?: 0
    val expSvc = pkgInfo.services?.count { it.exported } ?: 0
    val expPrv = pkgInfo.providers?.count { it.exported } ?: 0

    val dangerousPerms = setOf(
        "android.permission.READ_SMS", "android.permission.SEND_SMS",
        "android.permission.RECORD_AUDIO", "android.permission.CAMERA",
        "android.permission.ACCESS_FINE_LOCATION", "android.permission.READ_CONTACTS",
        "android.permission.QUERY_ALL_PACKAGES"
    )
    val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
    val risky = perms.filter { it in dangerousPerms }

    return buildList {
        add(LogLine("[APP] $pkgName | v${pkgInfo.versionName ?: "-"} | targetSdk ${appInfo.targetSdkVersion} | APK ${apkSizeMb}MB", LineSeverity.INFO))
        add(if (debuggable) LogLine("[RISK] Debuggable مفعل", LineSeverity.RISK) else LogLine("[SAFE] Debuggable متوقف", LineSeverity.SAFE))
        add(LogLine("[INFO] Exported -> Activities: $expAct | Services: $expSvc | Providers: $expPrv", if (expPrv > 0) LineSeverity.RISK else LineSeverity.WARN))
        if (risky.isEmpty()) add(LogLine("[SAFE] لا توجد صلاحيات حساسة معروفة", LineSeverity.SAFE))
        else add(LogLine("[RISK] صلاحيات حساسة: ${risky.joinToString(", ")}", LineSeverity.RISK))
    }
}

fun readSelinuxStatus(): String {
    return try {
        val f = File("/sys/fs/selinux/enforce")
        if (f.exists() && f.canRead()) {
            when (f.readText().trim()) { "1" -> "Enforcing"; "0" -> "Permissive"; else -> "Unknown" }
        } else "Restricted (Android 15)"
    } catch (_: Exception) { "Restricted" }
}

fun saveReport(context: Context, history: List<LogLine>): LogLine {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir, "reports")
    dir.mkdirs()
    val file = File(dir, "miniterm_pro_$stamp.txt")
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
