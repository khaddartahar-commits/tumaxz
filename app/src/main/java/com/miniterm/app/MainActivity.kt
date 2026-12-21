package com.miniterm.app

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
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
import java.net.Socket
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TerminalScreen() }
    }
}

@Composable
fun TerminalScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var commandInput by remember { mutableStateOf("") }
    var targetInput by remember { mutableStateOf("example.com") }
    val outputLines = remember {
        mutableStateListOf(
            "MiniTerm v1.1 [Security Audit & Terminal]",
            "الأزرار العلوية تفحص مباشرة؛ أو اكتب 'help'.",
            "--------------------------------------------"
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
        outputLines.add("$ $cmd")
        commandInput = ""
        scope.launch {
            val res = executeMiniCommand(context, cmd)
            if (res == "__CLEAR__") outputLines.clear() else outputLines.add(res)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1117))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = { runCommand("audit-phone") },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F6FEB))
            ) { Text("الهاتف", fontSize = 12.sp) }

            Button(
                onClick = { runCommand("audit-net ${targetInput.trim()}") },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F6FEB))
            ) { Text("الشبكة", fontSize = 12.sp) }

            Button(
                onClick = { runCommand("audit-web ${targetInput.trim()}") },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F6FEB))
            ) { Text("المواقع", fontSize = 12.sp) }

            Button(
                onClick = { runCommand("audit-apps") },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F6FEB))
            ) { Text("التطبيقات", fontSize = 12.sp) }

            Button(
                onClick = {
                    val opened = openTermux(context)
                    outputLines.add(
                        if (opened) "[Termux] تم فتح Termux."
                        else "[Termux] التطبيق غير مثبت (com.termux)."
                    )
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF238636))
            ) { Text("Termux", fontSize = 12.sp) }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161B22))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("هدف: ", color = Color(0xFF8B949E), fontSize = 12.sp)
            BasicTextField(
                value = targetInput,
                onValueChange = { targetInput = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                cursorBrush = SolidColor(Color(0xFF58A6FF)),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            items(outputLines) { line ->
                Text(
                    text = line,
                    color = if (line.startsWith("$ ")) Color(0xFF58A6FF) else Color(0xFF7EE787),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }

        HorizontalDivider(color = Color(0xFF30363D), thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$ ", color = Color(0xFF58A6FF), fontFamily = FontFamily.Monospace, fontSize = 15.sp)
            BasicTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 15.sp),
                cursorBrush = SolidColor(Color(0xFF7EE787)),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { runCommand(commandInput) }),
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { runCommand(commandInput) }) {
                Text("تشغيل", color = Color(0xFF7EE787))
            }
        }
    }
}

fun openTermux(context: Context): Boolean {
    val intent = context.packageManager.getLaunchIntentForPackage("com.termux") ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    return true
}

suspend fun executeMiniCommand(context: Context, input: String): String = withContext(Dispatchers.IO) {
    val parts = input.split(" ", limit = 2)
    val cmd = parts[0].lowercase()
    val arg = if (parts.size > 1) parts[1].trim() else ""
    return@withContext try {
        when (cmd) {
            "help" -> """
                audit-phone | audit-net [host] | audit-web <url> | audit-apps
                sys | apps [filter] | ports <host> | js <code> | sh <cmd> | clear
            """.trimIndent()
            "clear" -> "__CLEAR__"
            "audit-phone" -> auditPhone(context)
            "audit-net" -> auditNetwork(arg)
            "audit-web" -> if (arg.isEmpty()) "استخدم: audit-web example.com" else auditWebsite(arg)
            "audit-apps" -> auditApps(context)
            "ports" -> if (arg.isEmpty()) "استخدم: ports example.com" else scanPorts(arg)
            "sys" -> scanSystem(context)
            "apps" -> scanApps(context, arg)
            "js" -> if (arg.isEmpty()) "استخدم: js 2+2" else runJavaScript(arg)
            "sh" -> if (arg.isEmpty()) "استخدم: sh id" else runShell(arg)
            else -> runShell(input)
        }
    } catch (e: Exception) {
        "خطأ: ${e.message}"
    }
}

fun auditPhone(context: Context): String {
    val adbEnabled = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
    val devEnabled = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    val suPaths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/local/bin/su", "/data/local/xbin/su")
    val suFound = suPaths.any { File(it).exists() }
    val testKeys = Build.TAGS?.contains("test-keys") == true
    val selinux = runShell("getenforce").trim()

    val findings = mutableListOf<String>()
    if (adbEnabled) findings.add("ADB مفعل (أوقفها بعد الانتهاء)")
    if (devEnabled) findings.add("خيارات المطور مفعلة")
    if (suFound || testKeys) findings.add("مؤشرات Root/Test-Keys مكتشفة")
    if (selinux.equals("Permissive", true)) findings.add("SELinux في وضع Permissive")

    return """
        [فحص الهاتف الأمني]
        الجهاز: ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE}
        التصحيح الأمني: ${Build.VERSION.SECURITY_PATCH}
        SELinux: $selinux | ADB: $adbEnabled | Dev: $devEnabled
        مؤشرات Root/Test-Keys: ${suFound || testKeys}
        ملاحظات: ${if (findings.isEmpty()) "لا توجد مؤشرات بارزة" else findings.joinToString(" | ")}
    """.trimIndent()
}

fun auditNetwork(targetHost: String): String {
    val host = targetHost.ifBlank { "example.com" }
        .removePrefix("https://").removePrefix("http://").substringBefore("/")
    val ip = try { InetAddress.getByName(host).hostAddress } catch (_: Exception) { "غير متاح" }
    val portSummary = scanPorts(host)
    val routeInfo = runShell("ip route 2>/dev/null | head -n 3")
    return """
        [فحص الشبكة]
        الهدف: $host ($ip)
        المسار: ${routeInfo.replace("\n", " / ")}
        $portSummary
    """.trimIndent()
}

fun scanPorts(rawHost: String): String {
    val host = rawHost.removePrefix("https://").removePrefix("http://").substringBefore("/")
    val ports = listOf(21, 22, 53, 80, 443, 8080, 8443)
    val open = mutableListOf<Int>()
    for (p in ports) {
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, p), 1200)
                open.add(p)
            }
        } catch (_: Exception) {}
    }
    return "المنافذ المفتوحة (عينة): ${if (open.isEmpty()) "لا يوجد / محجوب" else open.joinToString(", ")}"
}

fun auditWebsite(raw: String): String {
    val host = raw.removePrefix("https://").removePrefix("http://").substringBefore("/")
    val urlStr = if (raw.startsWith("http")) raw else "https://$host"
    val start = System.currentTimeMillis()
    val ip = try { InetAddress.getByName(host).hostAddress } catch (_: Exception) { "غير معروف" }

    val conn = URL(urlStr).openConnection() as HttpURLConnection
    conn.connectTimeout = 6000
    conn.readTimeout = 6000
    conn.instanceFollowRedirects = false
    conn.requestMethod = "GET"
    val code = conn.responseCode
    val ms = System.currentTimeMillis() - start

    val server = conn.getHeaderField("Server") ?: "غير محدد"
    val powered = conn.getHeaderField("X-Powered-By") ?: "غير محدد"
    val hsts = conn.getHeaderField("Strict-Transport-Security")
    val csp = conn.getHeaderField("Content-Security-Policy")
    val xfo = conn.getHeaderField("X-Frame-Options")
    val xcto = conn.getHeaderField("X-Content-Type-Options")
    val loc = conn.getHeaderField("Location")

    val missing = mutableListOf<String>()
    if (!urlStr.startsWith("https://")) missing.add("HTTPS غير مفعل")
    if (hsts == null) missing.add("HSTS")
    if (csp == null) missing.add("CSP")
    if (xfo == null) missing.add("X-Frame-Options")
    if (xcto == null) missing.add("X-Content-Type-Options")
    conn.disconnect()

    return """
        [فحص الموقع البرمجي]
        الرابط: $urlStr ($ip) | HTTP $code (${ms}ms)
        Server: $server | X-Powered-By: $powered
        ${if (loc != null) "Redirect: $loc\n" else ""}رؤوس ناقصة/ملاحظات: ${if (missing.isEmpty()) "جيدة" else missing.joinToString(", ")}
    """.trimIndent()
}

fun auditApps(context: Context): String {
    val pm = context.packageManager
    val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
    val debuggable = mutableListOf<String>()
    val exportedActivities = mutableListOf<String>()

    for (app in apps) {
        val isUserApp = (app.flags and ApplicationInfo.FLAG_SYSTEM) == 0
        if (!isUserApp) continue
        if ((app.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            debuggable.add(app.packageName)
        }
        try {
            val pkgInfo = pm.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES)
            val expCount = pkgInfo.activities?.count { it.exported } ?: 0
            if (expCount > 0) {
                exportedActivities.add("${app.packageName}($expCount)")
            }
        } catch (_: Exception) {}
    }

    return """
        [فحص التطبيقات غير النظامية]
        Debuggable (${debuggable.size}): ${debuggable.take(15).joinToString(", ").ifEmpty { "لا يوجد" }}
        Exported Activities (${exportedActivities.size}): ${exportedActivities.take(15).joinToString(", ").ifEmpty { "لا يوجد" }}
    """.trimIndent()
}

fun scanSystem(context: Context): String {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mem)
    val stat = StatFs(Environment.getDataDirectory().path)
    val bat = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val lvl = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    return """
        الجهاز: ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE}
        الرام: ${mem.availMem / 1048576}MB / ${mem.totalMem / 1048576}MB
        التخزين: ${(stat.availableBlocksLong * stat.blockSizeLong) / 1073741824}GB / ${(stat.blockCountLong * stat.blockSizeLong) / 1073741824}GB
        البطارية: $lvl%
    """.trimIndent()
}

fun scanApps(context: Context, filter: String): String {
    val pm = context.packageManager
    val list = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        .filter {
            val label = pm.getApplicationLabel(it).toString()
            filter.isEmpty() || label.contains(filter, true) || it.packageName.contains(filter, true)
        }.take(40)
    if (list.isEmpty()) return "لا توجد تطبيقات مطابقة."
    return list.joinToString("\n") { "• ${pm.getApplicationLabel(it)} (${it.packageName})" }
}

fun runJavaScript(code: String): String {
    val rhino = RhinoContext.enter()
    rhino.optimizationLevel = -1
    return try {
        val scope = rhino.initStandardObjects()
        "JS => ${RhinoContext.toString(rhino.evaluateString(scope, code, "MiniTermJS", 1, null))}"
    } finally {
        RhinoContext.exit()
    }
}

fun runShell(command: String): String {
    val p = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
    val out = BufferedReader(InputStreamReader(p.inputStream)).readText()
    val err = BufferedReader(InputStreamReader(p.errorStream)).readText()
    p.waitFor()
    return (out + err).trim().ifEmpty { "(تم التنفيذ)" }
}
