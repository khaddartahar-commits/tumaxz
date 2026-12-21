package com.miniterm.app

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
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
    val outputLines = remember {
        mutableStateListOf(
            "MiniTerm v1.0 [Lightweight Engine]",
            "اكتب 'help' لعرض الأوامر.",
            "------------------------------------"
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
            .padding(12.dp)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            items(outputLines) { line ->
                Text(
                    text = line,
                    color = if (line.startsWith("$ ")) Color(0xFF58A6FF) else Color(0xFF7EE787),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }

        HorizontalDivider(color = Color(0xFF30363D), thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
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

suspend fun executeMiniCommand(context: Context, input: String): String = withContext(Dispatchers.IO) {
    val parts = input.split(" ", limit = 2)
    val cmd = parts[0].lowercase()
    val arg = if (parts.size > 1) parts[1].trim() else ""
    return@withContext try {
        when (cmd) {
            "help" -> "الأوامر: sys | apps [filter] | scan <url> | js <code> | sh <cmd> | clear"
            "clear" -> "__CLEAR__"
            "sys" -> scanSystem(context)
            "apps" -> scanApps(context, arg)
            "scan" -> if (arg.isEmpty()) "استخدم: scan google.com" else scanWebsite(arg)
            "js" -> if (arg.isEmpty()) "استخدم: js 2+2" else runJavaScript(arg)
            "sh" -> if (arg.isEmpty()) "استخدم: sh ls /sdcard" else runShell(arg)
            else -> runShell(input)
        }
    } catch (e: Exception) {
        "خطأ: ${e.message}"
    }
}

fun scanSystem(context: Context): String {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mem)
    val stat = StatFs(Environment.getDataDirectory().path)
    val bat = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val lvl = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    return """
        الجهاز: ${Build.MANUFACTURER} ${Build.MODEL}
        أندرويد: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
        المعمارية: ${Build.SUPPORTED_ABIS.joinToString(", ")}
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

fun scanWebsite(raw: String): String {
    val host = raw.removePrefix("https://").removePrefix("http://").substringBefore("/")
    val urlStr = if (raw.startsWith("http")) raw else "https://$host"
    val start = System.currentTimeMillis()
    val ip = try { InetAddress.getByName(host).hostAddress } catch (_: Exception) { "غير معروف" }
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    conn.connectTimeout = 5000
    conn.readTimeout = 5000
    conn.requestMethod = "HEAD"
    val code = conn.responseCode
    val ms = System.currentTimeMillis() - start
    val server = conn.getHeaderField("Server") ?: "غير محدد"
    conn.disconnect()
    return "IP: $ip | HTTP: $code | ${ms}ms | Server: $server"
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
