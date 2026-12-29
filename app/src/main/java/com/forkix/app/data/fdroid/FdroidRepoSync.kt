package com.forkix.app.data.fdroid

import com.forkix.app.data.local.CachedAppEntity
import com.forkix.app.data.local.FdroidRepoEntity
import com.forkix.app.data.local.ForkixDao
import com.forkix.app.data.network.HttpClientProvider

object FdroidRepoSync {
    suspend fun sync(dao: ForkixDao, repo: FdroidRepoEntity): Result<Int> = runCatching {
        val base = repo.url.trim().trimEnd('/')
        val candidates = listOf(
            "$base/index-v2.json",
            "$base/index-v1.json",
            if (base.endsWith(".json")) base else "$base/index.json",
        )
        var lastError: Throwable? = null
        var parsed: FdroidIndexParser.ParsedIndex? = null
        var usedBase = base
        for (url in candidates) {
            val text = runCatching { HttpClientProvider.fetchAbsoluteText(url) }.onFailure { lastError = it }.getOrNull()
            if (text.isNullOrBlank()) continue
            parsed = runCatching {
                FdroidIndexParser.parse(text, repoRootFromIndexUrl(url, base), repo.name.ifBlank { repo.url })
            }.onFailure { lastError = it }.getOrNull()
            if (parsed != null) {
                usedBase = repoRootFromIndexUrl(url, base)
                break
            }
        }
        val index = parsed ?: throw (lastError ?: IllegalStateException("No se pudo leer el índice F-Droid"))
        if (!FdroidIndexParser.fingerprintMatches(repo.fingerprint, index.fingerprint)) {
            error("La huella del repositorio no coincide")
        }
        val label = repo.name.ifBlank { index.repoName.ifBlank { repo.url } }
        dao.clearCartridgeApps(label)
        val entities = index.apps.map { app ->
            CachedAppEntity(
                id = "fdroid:${label}:${app.packageName}",
                name = app.name,
                packageName = app.packageName,
                author = label,
                description = app.summary,
                iconUrl = app.iconUrl,
                category = "utility",
                version = app.versionName,
                size = if (app.sizeBytes > 0) "${app.sizeBytes / (1024 * 1024)} MB" else "Varies",
                repo = "",
                downloadUrl = app.downloadUrl.ifBlank { "$usedBase/${app.apkName}" },
                releaseKeyword = app.apkName,
                cartridgeName = label,
            )
        }
        if (entities.isNotEmpty()) dao.upsertApps(entities)
        dao.upsertFdroidRepo(
            repo.copy(
                name = label,
                appCount = entities.size,
                lastSyncedAt = System.currentTimeMillis(),
            ),
        )
        entities.size
    }

    private fun repoRootFromIndexUrl(indexUrl: String, fallback: String): String {
        return indexUrl.substringBeforeLast('/').ifBlank { fallback }
    }
}
