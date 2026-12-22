package com.tumax.app.tools

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

object NetDiagTool {

    suspend fun handleCommand(args: List<String>): String = withContext(Dispatchers.IO) {
        if (args.isEmpty()) {
            return@withContext """
                === أداة تشخيص الشبكة والروابط ===
                الاستخدام:
                  netdiag dns <host>           : استخراج عناوين IP للنطاق
                  netdiag port <host> <port>   : فحص حالة المنفذ وزمن الاستجابة
                  netdiag headers <url>        : عرض رؤوس HTTP وحالة السيرفر
            """.trimIndent()
        }

        when (args[0].lowercase()) {
            "dns" -> {
                val host = args.getOrNull(1) ?: return@withContext "الاستخدام: netdiag dns <host>"
                resolveDns(host)
            }
            "port" -> {
                val host = args.getOrNull(1)
                val port = args.getOrNull(2)?.toIntOrNull()
                if (host == null || port == null) {
                    return@withContext "الاستخدام: netdiag port <host> <port>"
                }
                checkPort(host, port)
            }
            "headers" -> {
                val url = args.getOrNull(1) ?: return@withContext "الاستخدام: netdiag headers <url>"
                fetchHeaders(url)
            }
            else -> "أمر غير معروف: ${args[0]}. اكتب 'netdiag' لعرض الأوامر."
        }
    }

    private fun resolveDns(host: String): String {
        return try {
            val addresses = InetAddress.getAllByName(host)
            buildString {
                appendLine("=== نتائج DNS لـ $host ===")
                addresses.forEachIndexed { index, addr ->
                    appendLine("${index + 1}. ${addr.hostAddress}")
                }
            }.trimEnd()
        } catch (e: Exception) {
            "فشل DNS: ${e.message}"
        }
    }

    private fun checkPort(host: String, port: Int): String {
        val start = System.currentTimeMillis()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 5000)
            }
            val elapsed = System.currentTimeMillis() - start
            "المنفذ $port على $host : مفتوح (OPEN) — زمن الاستجابة: ${elapsed}ms"
        } catch (e: Exception) {
            "المنفذ $port على $host : مغلق أو غير قابل للوصول (${e.message})"
        }
    }

    private fun fetchHeaders(rawUrl: String): String {
        val urlString = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$rawUrl"
        }

        val start = System.currentTimeMillis()
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
            }
            val code = conn.responseCode
            val elapsed = System.currentTimeMillis() - start

            val output = buildString {
                appendLine("=== رؤوس HTTP ($urlString) ===")
                appendLine("الحالة: $code ${conn.responseMessage} (${elapsed}ms)")
                appendLine("الرابط النهائي: ${conn.url}")
                appendLine("--------------------------------")
                conn.headerFields.forEach { (key, values) ->
                    if (key != null) {
                        appendLine("$key: ${values.joinToString(", ")}")
                    }
                }
            }.trimEnd()

            conn.disconnect()
            output
        } catch (e: Exception) {
            "خطأ أثناء الاتصال: ${e.message}"
        }
    }
}
