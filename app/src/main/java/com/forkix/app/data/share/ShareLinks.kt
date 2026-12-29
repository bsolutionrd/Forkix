package com.forkix.app.data.share

import com.forkix.app.data.model.ForkixLinks
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object ShareLinks {
    fun appDeepLink(appId: String): String =
        "forkix://app/${encode(appId)}"

    fun listDeepLink(appIds: List<String>): String =
        "forkix://list?ids=${encode(appIds.joinToString(","))}"

    fun appWebLink(appId: String): String =
        "${ForkixLinks.WEB_BASE}/app/${encode(appId)}"

    fun listWebLink(appIds: List<String>): String =
        "${ForkixLinks.WEB_BASE}/list?ids=${encode(appIds.joinToString(","))}"

    fun parseAppId(uri: String): String? {
        val trimmed = uri.trim()
        val marker = "forkix://app/"
        if (trimmed.startsWith(marker, ignoreCase = true)) {
            return decode(trimmed.removePrefix(marker).substringBefore('?').substringBefore('/'))
                .takeIf { it.isNotBlank() }
        }
        val web = "${ForkixLinks.WEB_BASE}/app/"
        if (trimmed.startsWith(web, ignoreCase = true)) {
            return decode(trimmed.removePrefix(web).substringBefore('?').substringBefore('/'))
                .takeIf { it.isNotBlank() }
        }
        return null
    }

    fun parseListIds(uri: String): List<String> {
        val query = uri.substringAfter('?', missingDelimiterValue = "")
        if (query.isBlank()) return emptyList()
        val ids = query.split('&')
            .map { it.split('=', limit = 2) }
            .firstOrNull { it.first() == "ids" }
            ?.getOrNull(1)
            .orEmpty()
        if (ids.isBlank()) return emptyList()
        return decode(ids).split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private fun decode(value: String): String =
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
}
