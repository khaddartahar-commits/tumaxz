package com.tumax.app.tools

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object FacebookApiTool {
    private var accessToken: String? = null
    private const val API_BASE = "https://graph.facebook.com/v20.0"

    suspend fun handleCommand(args: List<String>): String = withContext(Dispatchers.IO) {
        if (args.isEmpty()) {
            return@withContext """
                === أداة فيسبوك لـ Tumax (Graph API) ===
                الاستخدام:
                  fb login <token>   : ربط الحساب باستخدام Access Token
                  fb me              : عرض كافة البيانات المتاحة لحسابك الشخصي
                  fb pages           : عرض الصفحات المرتبطة بالحساب وتفاصيلها
                  fb friends         : عرض الأصدقاء المتاحين عبر الـ API
                  fb logout          : مسح التوكن من الجلسة
            """.trimIndent()
        }

        when (args[0].lowercase()) {
            "login" -> {
                if (args.size < 2) return@withContext "الاستخدام: fb login <ACCESS_TOKEN>"
                accessToken = args[1]
                "تم حفظ Access Token للجلسة الحالية."
            }
            "logout" -> {
                accessToken = null
                "تم تسجيل الخروج ومسح التوكن."
            }
            "me" -> fetchEndpoint(
                "/me?fields=id,name,first_name,last_name,email,birthday,gender,hometown,location,locale,link"
            )
            "pages" -> fetchEndpoint(
                "/me/accounts?fields=id,name,category,about,fan_count,followers_count,website,emails,phone,location,link"
            )
            "friends" -> fetchEndpoint(
                "/me/friends?fields=id,name"
            )
            else -> "أمر غير معروف: ${args[0]}. اكتب 'fb' لعرض الأوامر."
        }
    }

    private fun fetchEndpoint(path: String): String {
        val token = accessToken ?: return "خطأ: يجب تسجيل الدخول أولاً عبر الأمر: fb login <token>"
        val separator = if (path.contains("?")) "&" else "?"
        val fullUrl = "$API_BASE$path${separator}access_token=$token"

        return try {
            val connection = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            connection.disconnect()

            "الحالة (HTTP $code):\n$response"
        } catch (e: Exception) {
            "خطأ في الاتصال: ${e.message}"
        }
    }
}
