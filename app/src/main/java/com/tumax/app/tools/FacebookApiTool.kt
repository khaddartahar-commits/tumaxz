package com.tumax.app.tools

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object FacebookApiTool {
    private var accessToken: String? = null
    private const val API_BASE = "https://graph.facebook.com/v20.0"

    suspend fun handleCommand(args: List<String>): String = withContext(Dispatchers.IO) {
        if (args.isEmpty()) {
            return@withContext """
                === أداة فحص حساب فيسبوك لـ Tumax (Graph API) ===
                الاستخدام:
                  fb login <token>    : تسجيل الدخول باستخدام Access Token
                  fb status           : التحقق من حالة الجلسة وصلاحية التوكن
                  fb me               : عرض معلومات حسابك الشخصي الكاملة المتاحة
                  fb pages            : عرض الصفحات التي تديرها
                  fb posts [limit]    : عرض آخر منشورات حسابك (افتراضياً 5)
                  fb photos [limit]   : عرض روابط أحدث الصور المرفوعة
                  fb permissions      : عرض الصلاحيات المفعّلة للتوكن
                  fb scan             : فحص شامل (الحساب + الصفحات + الصلاحيات)
                  fb logout           : تسجيل الخروج ومسح التوكن
            """.trimIndent()
        }

        when (args[0].lowercase()) {
            "login" -> {
                val token = args.getOrNull(1)
                    ?: return@withContext "الاستخدام: fb login <ACCESS_TOKEN>"
                accessToken = token.trim()
                val check = fetchJson("/me?fields=id,name")
                if (check.has("error")) {
                    accessToken = null
                    "فشل تسجيل الدخول: ${formatError(check)}"
                } else {
                    "تم تسجيل الدخول بنجاح كـ: ${check.optString("name")} (ID: ${check.optString("id")})"
                }
            }

            "logout" -> {
                accessToken = null
                "تم تسجيل الخروج ومسح Access Token من الجلسة."
            }

            "status" -> {
                if (accessToken == null) {
                    "الحالة: غير مسجل الدخول. استخدم: fb login <token>"
                } else {
                    val me = fetchJson("/me?fields=id,name")
                    if (me.has("error")) "التوكن غير صالح أو منتهي: ${formatError(me)}"
                    else "الحالة: متصل باسم ${me.optString("name")} (ID: ${me.optString("id")})"
                }
            }

            "me" -> formatProfile(
                fetchJson("/me?fields=id,name,first_name,last_name,email,birthday,gender,hometown,location,locale,link")
            )

            "pages" -> formatPages(
                fetchJson("/me/accounts?fields=id,name,category,fan_count,followers_count,website,emails,phone,link")
            )

            "posts" -> {
                val limit = args.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 25) ?: 5
                formatPosts(fetchJson("/me/posts?fields=id,message,created_time,story&limit=$limit"))
            }

            "photos" -> {
                val limit = args.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 20) ?: 5
                formatPhotos(fetchJson("/me/photos/uploaded?fields=id,name,created_time,link&limit=$limit"))
            }

            "permissions" -> formatPermissions(fetchJson("/me/permissions"))

            "scan" -> {
                if (accessToken == null) return@withContext "خطأ: سجّل الدخول أولاً عبر fb login <token>"
                buildString {
                    appendLine(formatProfile(fetchJson("/me?fields=id,name,email,birthday,gender,hometown,location,locale,link")))
                    appendLine()
                    appendLine(formatPages(fetchJson("/me/accounts?fields=id,name,category,fan_count,followers_count")))
                    appendLine()
                    appendLine(formatPermissions(fetchJson("/me/permissions")))
                }.trimEnd()
            }

            else -> "أمر غير معروف: ${args[0]}. اكتب 'fb' لعرض الأوامر."
        }
    }

    private fun fetchJson(path: String): JSONObject {
        val token = accessToken
            ?: return JSONObject().put("error", JSONObject().put("message", "يجب تسجيل الدخول أولاً."))
        val separator = if (path.contains("?")) "&" else "?"
        val fullUrl = "$API_BASE$path${separator}access_token=$token"

        return try {
            val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            conn.disconnect()
            JSONObject(body)
        } catch (e: Exception) {
            JSONObject().put("error", JSONObject().put("message", e.message ?: "خطأ في الاتصال"))
        }
    }

    private fun formatError(json: JSONObject): String =
        json.optJSONObject("error")?.optString("message") ?: "خطأ غير معروف"

    private fun formatProfile(json: JSONObject): String {
        if (json.has("error")) return "خطأ في جلب الملف الشخصي: ${formatError(json)}"
        return buildString {
            appendLine("=== معلومات الحساب الشخصي ===")
            appendLine("ID: ${json.optString("id", "-")}")
            appendLine("الاسم: ${json.optString("name", "-")}")
            appendLine("البريد الإلكتروني: ${json.optString("email", "غير متاح أو بدون صلاحية")}")
            appendLine("تاريخ الميلاد: ${json.optString("birthday", "غير متاح أو بدون صلاحية")}")
            appendLine("الجنس: ${json.optString("gender", "-")}")
            appendLine("المدينة الأصلية: ${json.optJSONObject("hometown")?.optString("name") ?: "-"}")
            appendLine("الموقع الحالي: ${json.optJSONObject("location")?.optString("name") ?: "-"}")
            appendLine("اللغة: ${json.optString("locale", "-")}")
            appendLine("الرابط: ${json.optString("link", "-")}")
        }.trimEnd()
    }

    private fun formatPages(json: JSONObject): String {
        if (json.has("error")) return "خطأ في جلب الصفحات: ${formatError(json)}"
        val data = json.optJSONArray("data") ?: JSONArray()
        return buildString {
            appendLine("=== الصفحات التي تديرها (${data.length()}) ===")
            if (data.length() == 0) {
                appendLine("لا توجد صفحات متاحة (تأكد من صلاحية pages_show_list).")
            } else {
                for (i in 0 until data.length()) {
                    val p = data.getJSONObject(i)
                    appendLine("${i + 1}. ${p.optString("name")} | ID: ${p.optString("id")} | الفئة: ${p.optString("category")}")
                    appendLine("   المعجبون: ${p.optInt("fan_count", 0)} | المتابعون: ${p.optInt("followers_count", 0)}")
                }
            }
        }.trimEnd()
    }

    private fun formatPosts(json: JSONObject): String {
        if (json.has("error")) return "خطأ في جلب المنشورات: ${formatError(json)}"
        val data = json.optJSONArray("data") ?: JSONArray()
        return buildString {
            appendLine("=== آخر المنشورات (${data.length()}) ===")
            for (i in 0 until data.length()) {
                val post = data.getJSONObject(i)
                val text = post.optString("message").ifBlank { post.optString("story", "(بدون نص)") }
                appendLine("${i + 1}. [${post.optString("created_time")}] $text")
            }
        }.trimEnd()
    }

    private fun formatPhotos(json: JSONObject): String {
        if (json.has("error")) return "خطأ في جلب الصور: ${formatError(json)}"
        val data = json.optJSONArray("data") ?: JSONArray()
        return buildString {
            appendLine("=== أحدث الصور (${data.length()}) ===")
            for (i in 0 until data.length()) {
                val ph = data.getJSONObject(i)
                appendLine("${i + 1}. [${ph.optString("created_time")}] ${ph.optString("link", ph.optString("id"))}")
            }
        }.trimEnd()
    }

    private fun formatPermissions(json: JSONObject): String {
        if (json.has("error")) return "خطأ في جلب الصلاحيات: ${formatError(json)}"
        val data = json.optJSONArray("data") ?: JSONArray()
        return buildString {
            appendLine("=== الصلاحيات المفعّلة للتوكن ===")
            for (i in 0 until data.length()) {
                val perm = data.getJSONObject(i)
                appendLine("- ${perm.optString("permission")}: ${perm.optString("status")}")
            }
        }.trimEnd()
    }
}
