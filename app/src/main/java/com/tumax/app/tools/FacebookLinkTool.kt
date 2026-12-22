package com.tumax.app.tools

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

object FacebookLinkTool {

    private val trackingParams = setOf(
        "fbclid", "mibextid", "ref", "ref_type", "ref_src",
        "__tn__", "__cft__[0]", "epa", "hc_ref", "fref",
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content"
    )

    fun handleCommand(args: List<String>): String {
        if (args.isEmpty()) {
            return """
                === أداة تنظيف وفحص روابط فيسبوك ===
                الاستخدام:
                  fblink clean <url>    : إزالة معرّفات التتبع من الرابط
                  fblink unwrap <url>   : فك رابط التوجيه (l.facebook.com)
                  fblink info <url>     : تحليل الرابط واستخراج المسار والمعرّف
            """.trimIndent()
        }

        val action = args[0].lowercase()
        val rawUrl = args.getOrNull(1) ?: return "خطأ: يرجى تمرير الرابط بعد الأمر."

        return when (action) {
            "clean" -> cleanUrl(rawUrl)
            "unwrap" -> unwrapRedirect(rawUrl)
            "info" -> analyzeUrl(rawUrl)
            else -> "أمر غير معروف: $action. اكتب 'fblink' لعرض الأوامر."
        }
    }

    private fun cleanUrl(rawUrl: String): String {
        return try {
            val uri = URI(rawUrl.trim())
            val query = uri.rawQuery
            val cleanQuery = if (!query.isNullOrBlank()) {
                query.split("&")
                    .filter { param ->
                        val key = param.substringBefore("=").lowercase()
                        key !in trackingParams && !key.startsWith("__cft__")
                    }
                    .joinToString("&")
                    .ifBlank { null }
            } else {
                null
            }

            val cleaned = URI(
                uri.scheme,
                uri.authority,
                uri.path,
                cleanQuery,
                uri.fragment
            ).toString()

            "الرابط النظيف:\n$cleaned"
        } catch (e: Exception) {
            "خطأ في تحليل الرابط: ${e.message}"
        }
    }

    private fun unwrapRedirect(rawUrl: String): String {
        return try {
            val uri = URI(rawUrl.trim())
            val query = uri.rawQuery ?: return "لا يحتوي هذا الرابط على معرّف توجيه."
            val targetParam = query.split("&").firstOrNull { it.startsWith("u=") }
                ?: return "لم يتم العثور على رابط داخلي (u=) لفكه."

            val decoded = URLDecoder.decode(
                targetParam.removePrefix("u="),
                StandardCharsets.UTF_8.name()
            )
            "الرابط الأصلي المباشر:\n$decoded"
        } catch (e: Exception) {
            "خطأ أثناء فك الرابط: ${e.message}"
        }
    }

    private fun analyzeUrl(rawUrl: String): String {
        return try {
            val uri = URI(rawUrl.trim())
            val pathSegments = uri.path.orEmpty().split("/").filter { it.isNotBlank() }
            val queryMap = uri.rawQuery.orEmpty()
                .split("&")
                .filter { it.contains("=") }
                .associate {
                    it.substringBefore("=") to URLDecoder.decode(
                        it.substringAfter("="),
                        StandardCharsets.UTF_8.name()
                    )
                }

            val id = queryMap["id"] ?: pathSegments.lastOrNull() ?: "غير محدد"
            buildString {
                appendLine("=== تحليل رابط فيسبوك ===")
                appendLine("النطاق: ${uri.host ?: "غير معروف"}")
                appendLine("المسار: ${uri.path ?: "/"}")
                appendLine("المعرّف المحتمل (ID/Username): $id")
                appendLine("عدد المعاملات (Params): ${queryMap.size}")
            }.trimEnd()
        } catch (e: Exception) {
            "خطأ في قراءة الرابط: ${e.message}"
        }
    }
}
