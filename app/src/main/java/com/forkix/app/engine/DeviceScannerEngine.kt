package com.forkix.app.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.repo.QuizInput
import java.security.MessageDigest
import java.util.Locale

data class InstalledAppMatch(
    val app: ForkixAppItem,
    val installedVersion: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val isPendingBuild: Boolean = false,
    val installedVersionCode: Long = 0L,
    val latestVersionCode: Long = 0L,
    val signatureMismatch: Boolean = false,
    val installedPackageName: String = "",
    val packageAlias: Boolean = false,
) {
    val devicePackageName: String
        get() = installedPackageName.ifBlank { app.packageName }
}

data class DeviceScanReport(
    val oemKey: String,
    val deviceDisplay: String,
    val scannedPackages: List<String>,
    val enabledPackageSet: Set<String>,
    val defaultBrowserPkg: String?,
    val defaultBrowserLabel: String,
    val flaggedBrowserTrigger: String?,
    val subscriptionTriggers: Set<String>,
    val trackerTriggers: Set<String>,
    val alreadyUpgradedCount: Int,
) {
    val subscriptionCount: Int get() = subscriptionTriggers.size
    val trackerAndBrowserCount: Int get() = trackerTriggers.size + (if (flaggedBrowserTrigger != null) 1 else 0)
    val replaceableTotalCount: Int get() = subscriptionCount + trackerAndBrowserCount
}

/**
 * 100% offline, zero-network diagnostic scanner powered by QUERY_ALL_PACKAGES.
 * Inspects only what apps can be upgraded or replaced (no debloating).
 */
object DeviceScannerEngine {

    private val PRIVACY_BROWSERS = setOf(
        "com.brave.browser",
        "org.mozilla.firefox",
        "org.mozilla.fennec_fdroid",
        "org.cromite.cromite",
        "net.mullvad.mullvadbrowser",
        "org.torproject.torbrowser",
        "com.duckduckgo.mobile.android",
    )

    private val REPLACEMENT_EQUIVALENTS: Map<String, Set<String>> = mapOf(
        "youtube" to setOf("app.morphe.android.youtube", "org.schabi.newpipe", "InfinityLoop1309.NewPipeEnhanced", "app.revanced.android.youtube"),
        "yt_music" to setOf("app.morphe.android.apps.youtube.music", "com.dd3boh.outertune", "com.metrolist.music", "com.maxrave.simpmusic"),
        "spotify" to setOf("com.dd3boh.outertune", "com.metrolist.music", "oss.krtirtho.spotube", "com.maxrave.simpmusic", "app.morphe.android.apps.youtube.music"),
        "apple_music" to setOf("com.dd3boh.outertune", "com.metrolist.music", "app.morphe.android.apps.youtube.music"),
        "audible" to setOf("de.ph1b.audiobook", "de.danoeh.antennapod"),
        "poweramp" to setOf("org.oxycblt.auxio"),
        "netflix" to setOf("com.stremio.one", "com.lagradost.cloudstream3", "pro.watchwave.app", "org.jellyfin.mobile", "dev.jdtech.jellyfin", "org.xbmc.kodi"),
        "prime_video" to setOf("com.stremio.one", "com.lagradost.cloudstream3", "org.jellyfin.mobile", "dev.jdtech.jellyfin", "org.xbmc.kodi"),
        "hotstar" to setOf("com.lagradost.cloudstream3", "org.xbmc.kodi", "com.stremio.one"),
        "sonyliv" to setOf("com.lagradost.cloudstream3", "org.xbmc.kodi"),
        "zee5" to setOf("com.lagradost.cloudstream3", "org.xbmc.kodi"),
        "crunchyroll" to setOf("ani.dantotsu", "xyz.jmir.tachiyomi.mi"),
        "twitch" to setOf("com.github.andreyasadchy.xtra"),
        "chatgpt" to setOf("com.pocketpalai"),
        "claude" to setOf("com.pocketpalai"),
        "gemini" to setOf("com.pocketpalai"),
        "ynab" to setOf("com.budget.tracker_app"),
        "moon_reader" to setOf("org.koreader.launcher", "com.foobnix.pro.pdf.reader"),
        "adobe_scan" to setOf("com.akylas.documentscanner"),
        "camscanner" to setOf("com.akylas.documentscanner"),
        "wps_office" to setOf("dev.libreon.app", "com.collabora.libreoffice"),
        "google_photos" to setOf("app.morphe.android.apps.photos", "io.ente.photos.independent", "io.ente.photos", "org.fossify.gallery"),
        "truecaller" to setOf("spam.blocker", "org.fossify.contacts", "org.fossify.phone"),
        "ticktick" to setOf("org.tasks", "com.superproductivity.superproductivity"),
        "strava" to setOf("de.dennisguse.opentracks", "de.tadris.fitness", "org.runnerup.free"),
        "gmail" to setOf("de.tutao.tutanota", "ch.protonmail.android", "net.thunderbird.android"),
        "google_maps" to setOf("app.organicmaps", "net.osmand.plus"),
        "google_drive" to setOf("com.nextcloud.client", "org.cryptomator"),
        "chrome" to setOf("com.brave.browser", "org.cromite.cromite", "org.mozilla.firefox", "org.ironfoxoss.ironfox"),
        "samsung" to setOf("com.brave.browser", "org.cromite.cromite", "org.mozilla.firefox", "org.ironfoxoss.ironfox"),
        "edge" to setOf("com.brave.browser", "org.cromite.cromite", "org.mozilla.firefox", "org.ironfoxoss.ironfox"),
    )

    fun detectBrandKey(): String {
        val mfg = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase(Locale.ROOT)
        return when {
            mfg.contains("xiaomi") || mfg.contains("redmi") || mfg.contains("poco") -> "xiaomi"
            mfg.contains("samsung") -> "samsung"
            mfg.contains("google") -> "pixel"
            mfg.contains("oneplus") -> "oneplus"
            mfg.contains("realme") -> "realme"
            mfg.contains("motorola") -> "motorola"
            else -> "other"
        }
    }

    fun getInstalledPackagesInfo(context: Context): List<PackageInfo> {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
        }.getOrDefault(emptyList())
    }

    fun getInstalledPackagesMap(context: Context): Map<String, String> =
        getInstalledPackagesInfo(context)
            .filter { it.applicationInfo?.enabled != false }
            .associate { it.packageName to (it.versionName ?: "") }

    private fun resolveDefaultBrowserPackage(context: Context): String? {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            info?.activityInfo?.packageName?.takeIf { it != "android" }
        }.getOrNull()
    }

    fun scanDevice(context: Context): DeviceScanReport {
        val oemKey = detectBrandKey()
        val mfgLabel = oemKey.uppercase(Locale.ROOT)
        val deviceDisplay = "$mfgLabel · ANDROID ${Build.VERSION.RELEASE}"

        val allInfos = getInstalledPackagesInfo(context)
        val enabledInfos = allInfos.filter { it.applicationInfo?.enabled == true }
        val enabledSet = enabledInfos.mapTo(HashSet()) { it.packageName }

        val telemetryNames = enabledInfos
            .map { it.packageName }
            .sortedBy { if (it.startsWith("com.android")) 1 else 0 }

        var alreadyUpgraded = 0
        fun isAlreadyUpgraded(triggerKey: String): Boolean {
            val replacements = REPLACEMENT_EQUIVALENTS[triggerKey] ?: return false
            val hit = replacements.any { it in enabledSet }
            if (hit) alreadyUpgraded++
            return hit
        }

        val defaultBrowser = resolveDefaultBrowserPackage(context)
        val hasPrivacyBrowser = PRIVACY_BROWSERS.any { it in enabledSet }
        val defaultBrowserLabel = when (defaultBrowser) {
            "com.android.chrome" -> "Google Chrome"
            "com.sec.android.app.sbrowser" -> "Samsung Internet"
            "com.microsoft.emmx" -> "Microsoft Edge"
            "com.opera.browser", "com.opera.mini.native" -> "Opera"
            "com.UCMobile.intl" -> "UC Browser"
            "com.brave.browser", "com.brave.browser_nightly" -> "Brave (Private)"
            "org.cromite.cromite" -> "Cromite (Private)"
            "org.mozilla.firefox", "org.mozilla.fennec_fdroid" -> "Firefox"
            "com.duckduckgo.mobile.android" -> "DuckDuckGo (Private)"
            "org.ironfoxoss.ironfox" -> "IronFox (Private)"
            else -> defaultBrowser?.substringAfterLast('.')?.replaceFirstChar { it.uppercase() } ?: "Chrome / System"
        }
        val browserTrigger = when {
            defaultBrowser == "com.android.chrome" -> "chrome"
            defaultBrowser == "com.sec.android.app.sbrowser" -> "samsung"
            defaultBrowser == "com.microsoft.emmx" -> "edge"
            defaultBrowser in setOf("com.opera.browser", "com.opera.mini.native", "com.UCMobile.intl") -> "chrome"
            defaultBrowser == null && !hasPrivacyBrowser && "com.android.chrome" in enabledSet -> "chrome"
            else -> null
        }

        val subs = mutableSetOf<String>()
        if ("com.google.android.youtube" in enabledSet && !isAlreadyUpgraded("youtube")) subs += "youtube"
        if ("com.google.android.apps.youtube.music" in enabledSet && !isAlreadyUpgraded("yt_music")) subs += "yt_music"
        if ("com.spotify.music" in enabledSet && !isAlreadyUpgraded("spotify")) subs += "spotify"
        if ("com.apple.android.music" in enabledSet && !isAlreadyUpgraded("apple_music")) subs += "apple_music"
        if ("com.audible.application" in enabledSet && !isAlreadyUpgraded("audible")) subs += "audible"
        if (("com.maxmpz.audioplayer.unlock" in enabledSet || "com.maxmpz.audioplayer" in enabledSet) && !isAlreadyUpgraded("poweramp")) subs += "poweramp"
        if ("com.jio.media.jiobeats" in enabledSet && !isAlreadyUpgraded("spotify")) subs += "jiosaavn"
        if ("com.netflix.mediaclient" in enabledSet && !isAlreadyUpgraded("netflix")) subs += "netflix"
        if ("com.amazon.avod.thirdpartyclient" in enabledSet && !isAlreadyUpgraded("prime_video")) subs += "prime_video"
        if ("in.startv.hotstar" in enabledSet && !isAlreadyUpgraded("hotstar")) subs += "hotstar"
        if ("com.sonyliv" in enabledSet && !isAlreadyUpgraded("sonyliv")) subs += "sonyliv"
        if ("com.graymatrix.did" in enabledSet && !isAlreadyUpgraded("zee5")) subs += "zee5"
        if ("com.crunchyroll.crunchyroid" in enabledSet && !isAlreadyUpgraded("crunchyroll")) subs += "crunchyroll"
        if ("tv.twitch.android.app" in enabledSet && !isAlreadyUpgraded("twitch")) subs += "twitch"
        if ("com.openai.chatgpt" in enabledSet && !isAlreadyUpgraded("chatgpt")) subs += "chatgpt"
        if ("com.anthropic.claude" in enabledSet && !isAlreadyUpgraded("claude")) subs += "claude"
        if ("com.google.android.apps.bard" in enabledSet && !isAlreadyUpgraded("gemini")) subs += "gemini"
        if ("com.canva.editor" in enabledSet) subs += "canva"
        if ("com.adobe.scan.android" in enabledSet && !isAlreadyUpgraded("adobe_scan")) subs += "adobe_scan"
        if ("cn.wps.moffice_eng" in enabledSet && !isAlreadyUpgraded("wps_office")) subs += "wps_office"
        if ("com.truecaller" in enabledSet && !isAlreadyUpgraded("truecaller")) subs += "truecaller"
        if ("ginlemon.flowerfree" in enabledSet) subs += "smart_launcher"
        if ("com.teslacoilsw.launcher" in enabledSet || "com.teslacoilsw.launcher.prime" in enabledSet) subs += "nova_launcher"
        if ("bitpit.launcher" in enabledSet) subs += "niagara"
        if ("com.duolingo" in enabledSet) subs += "duolingo"
        if ("com.microblink.photomath" in enabledSet) subs += "photomath"
        if ("com.adobe.lrmobile" in enabledSet) subs += "lightroom"
        if ("com.strava" in enabledSet && !isAlreadyUpgraded("strava")) subs += "strava"
        if ("com.hevy" in enabledSet) subs += "hevy"
        if ("com.intsig.camscanner" in enabledSet && !isAlreadyUpgraded("camscanner")) subs += "camscanner"
        if ("com.ticktick.task" in enabledSet && !isAlreadyUpgraded("ticktick")) subs += "ticktick"
        if ("com.xodo.pdf.reader" in enabledSet) subs += "xodo"
        if ("pl.solidexplorer2" in enabledSet) subs += "solid_explorer"
        if ("nextapp.fx" in enabledSet) subs += "fx_explorer"
        if ("ru.zdevs.zarchiver.pro" in enabledSet) subs += "file_manager"
        if ("com.youneedabudget.evergreen.app" in enabledSet && !isAlreadyUpgraded("ynab")) subs += "ynab"
        if (("com.flyersoft.moonreaderp" in enabledSet || "org.readera.premium" in enabledSet) && !isAlreadyUpgraded("moon_reader")) subs += "moon_reader"
        if ("net.dinglisch.android.taskerm" in enabledSet) subs += "tasker"
        if ("com.arlosoft.macrodroid" in enabledSet) subs += "macrodroid"

        val trackers = mutableSetOf<String>()
        if ("com.google.android.apps.photos" in enabledSet && !isAlreadyUpgraded("google_photos")) trackers += "google_photos"
        if ("com.google.android.gm" in enabledSet && !isAlreadyUpgraded("gmail")) trackers += "gmail"
        if ("com.google.android.apps.maps" in enabledSet && !isAlreadyUpgraded("google_maps")) trackers += "google_maps"
        if (("com.google.android.apps.docs" in enabledSet || "com.google.android.apps.docs.editors.docs" in enabledSet) && !isAlreadyUpgraded("google_drive")) trackers += "google_drive"
        if ("com.instagram.android" in enabledSet) trackers += "instagram"
        if ("com.facebook.katana" in enabledSet) trackers += "facebook"
        if ("com.reddit.frontpage" in enabledSet) trackers += "reddit"
        if ("com.pinterest" in enabledSet) trackers += "pinterest"
        if ("com.twitter.android" in enabledSet) trackers += "twitter"
        if ("com.zhiliaoapp.musically" in enabledSet) trackers += "tiktok"
        if ("com.discord" in enabledSet) trackers += "discord"
        if ("com.whatsapp" in enabledSet) trackers += "whatsapp"

        return DeviceScanReport(
            oemKey = oemKey,
            deviceDisplay = deviceDisplay,
            scannedPackages = telemetryNames,
            enabledPackageSet = enabledSet,
            defaultBrowserPkg = defaultBrowser,
            defaultBrowserLabel = defaultBrowserLabel,
            flaggedBrowserTrigger = browserTrigger,
            subscriptionTriggers = subs,
            trackerTriggers = trackers,
            alreadyUpgradedCount = alreadyUpgraded,
        )
    }

    fun reportToQuizInput(report: DeviceScanReport): QuizInput = QuizInput(
        selectedApps = report.subscriptionTriggers + report.trackerTriggers,
        browser = report.flaggedBrowserTrigger,
        brand = report.oemKey,
    )

    private val STOCK_STORE_INSTALLERS = setOf(
        "com.android.vending",
        "com.xiaomi.mipicks",
        "com.xiaomi.market",
        "com.sec.android.app.samsungapps",
        "com.heytap.market",
        "com.oppo.market",
        "com.bbk.appstore",
        "com.vivo.appstore",
        "com.huawei.appmarket",
        "com.amazon.venezia",
    )

    private val KNOWN_STOCK_PLAY_SIGNATURES = setOf(
        // Meta (Instagram / Facebook / Messenger) & major stock Play Store apps
        "c54e023c6c106024607d2f2b7aa0cb22f684c14e9a623f4ee1f8665f199f22ab",
        "3582d06d0ef6f1bc9d1d12606798f8c26b9a57072f8f85a6f7f563d86728c5c8",
        "e4b0a5e8f8b2d2b0b34136270e89365b0bc0310f8680183c8d45c63ed93c3d59",
    )

    fun isPendingBuildVersion(version: String): Boolean {
        val clean = version.trim().lowercase(Locale.ROOT)
        return clean.isEmpty() ||
            clean == "queued" ||
            clean == "pending" ||
            clean == "building" ||
            clean == "latest"
    }

    private fun parseNumericParts(version: String): List<Long>? {
        val trimmed = version.trim()
        if (trimmed.isEmpty()) return null
        val dotted = Regex("""(\d+(?:\.\d+)+)""").find(trimmed)?.groupValues?.get(1)
        if (dotted != null) {
            return dotted.split('.').mapNotNull { it.toLongOrNull() }.takeIf { it.isNotEmpty() }
        }
        val clean = trimmed.removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .substringBefore(' ')
        if (clean.isEmpty() || !clean.all(Char::isDigit)) return null
        return listOfNotNull(clean.toLongOrNull()).takeIf { it.isNotEmpty() }
    }

    private fun prereleaseParts(version: String): List<Long>? {
        val dash = version.indexOf('-')
        if (dash < 0 || dash == version.lastIndex) return null
        val parts = Regex("""\d+""").findAll(version.substring(dash + 1))
            .mapNotNull { it.value.toLongOrNull() }
            .toList()
        return parts.ifEmpty { listOf(0L) }
    }

    /** Returns Pair(hasUpdate, isPendingBuild). Never marks unresolved builds or older cached tags as updatable. */
    fun computeUpdateState(
        latestVersion: String,
        installedVersion: String,
        latestVersionCode: Long = 0L,
        installedVersionCode: Long = 0L,
    ): Pair<Boolean, Boolean> {
        if (isPendingBuildVersion(latestVersion)) return false to true
        if (latestVersionCode > 0L && installedVersionCode > 0L) {
            return (latestVersionCode > installedVersionCode) to false
        }
        val normLatest = latestVersion.trim().removePrefix("v").removePrefix("V")
        val normInst = installedVersion.trim().removePrefix("v").removePrefix("V")
        if (normLatest.equals(normInst, ignoreCase = true)) return false to false
        // Un entero largo (etiqueta de release o versionCode) no es un versionName comparable
        // con una versión punteada instalada, p. ej. Instagram 260874 frente a 460.0.0.45.74.
        if (VersionLabels.looksLikeBuildTag(normLatest) && VersionLabels.looksLikeDottedVersion(normInst)) {
            return false to false
        }

        val latestNums = parseNumericParts(normLatest)
        val instNums = parseNumericParts(normInst)
        if (latestNums != null && instNums != null) {
            val maxLen = maxOf(latestNums.size, instNums.size)
            for (i in 0 until maxLen) {
                val a = latestNums.getOrElse(i) { 0L }
                val b = instNums.getOrElse(i) { 0L }
                if (a != b) return (a > b) to false
            }
            // Same numeric core: a stable build is newer than its own prerelease,
            // and a higher -dev.N is newer than a lower one.
            val latestPre = prereleaseParts(normLatest)
            val instPre = prereleaseParts(normInst)
            if (latestPre == null && instPre != null) return true to false
            if (latestPre != null && instPre == null) return false to false
            if (latestPre != null && instPre != null) {
                val preLen = maxOf(latestPre.size, instPre.size)
                for (i in 0 until preLen) {
                    val a = latestPre.getOrElse(i) { 0L }
                    val b = instPre.getOrElse(i) { 0L }
                    if (a != b) return (a > b) to false
                }
            }
            return false to false
        }

        val alnumLatest = normLatest.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        val alnumInst = normInst.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        if (alnumLatest.isNotEmpty() && alnumLatest == alnumInst) return false to false
        return (latestNums != null) to false
    }

    /**
     * Prevents Play Store / OEM stock apps that share a package name with Morphe/Piko builds
     * (e.g. Instagram, Reddit, Truecaller, Nova, Smart Launcher) from showing false matches.
     */
    fun isStockAppCollisionForMod(
        trustTier: TrustTier,
        isSystemApp: Boolean,
        installerPackage: String?,
        certSha256: String?,
        pinnedSha256: String,
    ): Boolean {
        if (trustTier != TrustTier.UNOFFICIAL) return false
        if (isSystemApp) return true
        if (!installerPackage.isNullOrBlank() && installerPackage in STOCK_STORE_INSTALLERS) return true
        val sig = certSha256?.lowercase(Locale.ROOT)
        if (sig != null && sig in KNOWN_STOCK_PLAY_SIGNATURES) return true
        return false
    }

    /**
     * Paquete realmente instalado para esta ficha, ignorando la app de fábrica
     * que el mod reemplaza (p. ej. YouTube de Play frente a YouTube Morphe).
     */
    fun liveInstalledPackage(context: Context, item: ForkixAppItem): String? {
        val pm = context.packageManager
        val allInfos = getInstalledPackagesInfo(context)
            .filter { it.applicationInfo?.enabled != false }
            .associateBy { it.packageName }
        return InstalledCatalogLookup.candidatePackages(item).firstOrNull { pkg ->
            val candidate = allInfos[pkg] ?: return@firstOrNull false
            if (item.trustTier == TrustTier.UNOFFICIAL || pkg != item.packageName) {
                val isSys = ((candidate.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                val installer = getInstallerPkg(pm, pkg)
                val cert = InstalledAppInspector.installedCertSha256(context, pkg)
                    ?: getInstalledCertSha256(pm, pkg)
                if (isStockAppCollisionForMod(
                        trustTier = if (item.trustTier == TrustTier.UNOFFICIAL) item.trustTier else TrustTier.UNOFFICIAL,
                        isSystemApp = isSys,
                        installerPackage = installer,
                        certSha256 = cert,
                        pinnedSha256 = item.signingFingerprint,
                    )
                ) {
                    return@firstOrNull false
                }
            }
            true
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledCertSha256(pm: PackageManager, pkg: String): String? = runCatching {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(pkg, flags)
        }
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pi.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            pi.signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching null
        MessageDigest.getInstance("SHA-256").digest(sigBytes).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun getInstallerPkg(pm: PackageManager, pkg: String): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            pm.getInstallerPackageName(pkg)
        }
    }.getOrNull()

    fun matchInstalledCatalogApps(
        context: Context,
        catalogApps: List<ForkixAppItem>,
        latestVersions: Map<String, String>,
        satisfiedUpdates: Map<String, String> = emptyMap(),
        latestVersionCodes: Map<String, Long> = emptyMap(),
    ): List<InstalledAppMatch> {
        val pm = context.packageManager
        val allInfos = getInstalledPackagesInfo(context)
            .filter { it.applicationInfo?.enabled != false }
            .associateBy { it.packageName }

        return catalogApps.mapNotNull { item ->
            val resolvedPkg = InstalledCatalogLookup.candidatePackages(item).firstOrNull { pkg ->
                val candidate = allInfos[pkg] ?: return@firstOrNull false
                if (item.trustTier == TrustTier.UNOFFICIAL || pkg != item.packageName) {
                    val isSys = ((candidate.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                    val installer = getInstallerPkg(pm, pkg)
                    val cert = InstalledAppInspector.installedCertSha256(context, pkg)
                        ?: getInstalledCertSha256(pm, pkg)
                    if (isStockAppCollisionForMod(
                            trustTier = if (item.trustTier == TrustTier.UNOFFICIAL) item.trustTier else TrustTier.UNOFFICIAL,
                            isSystemApp = isSys,
                            installerPackage = installer,
                            certSha256 = cert,
                            pinnedSha256 = item.signingFingerprint,
                        )
                    ) {
                        return@firstOrNull false
                    }
                }
                true
            } ?: return@mapNotNull null
            val info = allInfos[resolvedPkg] ?: return@mapNotNull null
            val instVer = info.versionName ?: ""
            val instCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            val installedCerts = InstalledAppInspector.installedCerts(context, resolvedPkg)
            val installedHashes = installedCerts?.allSha256.orEmpty()
            if (item.trustTier == TrustTier.UNOFFICIAL) {
                val isSys = ((info.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0
                val installer = getInstallerPkg(pm, resolvedPkg)
                val cert = installedHashes.firstOrNull() ?: getInstalledCertSha256(pm, resolvedPkg)
                if (isStockAppCollisionForMod(item.trustTier, isSys, installer, cert, item.signingFingerprint)) {
                    return@mapNotNull null
                }
            }
            val rawLatest = VersionLabels.completeFromAsset(
                latestVersions[item.id]?.ifBlank { item.version } ?: item.version,
                item.downloadUrl,
            )
            val latestCode = latestVersionCodes[item.id] ?: item.versionCode
            val (rawHasUpdate, pendingBuild) = computeUpdateState(
                latestVersion = rawLatest,
                installedVersion = instVer,
                latestVersionCode = latestCode,
                installedVersionCode = instCode,
            )
            val satisfiedTag = satisfiedUpdates[item.packageName]
            val alreadySatisfied = !satisfiedTag.isNullOrBlank() &&
                satisfiedTag.trim().removePrefix("v").removePrefix("V")
                    .equals(rawLatest.trim().removePrefix("v").removePrefix("V"), ignoreCase = true)
            val pin = item.signingFingerprint
            val pinMismatch = pin.isNotBlank() &&
                SigningCertMatch.normalize(pin).length >= 64 &&
                installedHashes.isNotEmpty() &&
                !SigningCertMatch.pinMatches(installedHashes, pin)
            val packageAlias = resolvedPkg != item.packageName
            val signatureMismatch = pinMismatch || packageAlias
            val hasUpdate = rawHasUpdate && !alreadySatisfied && !signatureMismatch
            InstalledAppMatch(
                app = item,
                installedVersion = instVer.ifBlank { "installed" },
                latestVersion = if (pendingBuild) "Building" else rawLatest,
                hasUpdate = hasUpdate,
                isPendingBuild = pendingBuild,
                installedVersionCode = instCode,
                latestVersionCode = latestCode,
                signatureMismatch = signatureMismatch,
                installedPackageName = resolvedPkg,
                packageAlias = packageAlias,
            )
        }
    }
}
