package app.handset.store.data.repo

import app.handset.store.data.model.CurrencyCatalog
import app.handset.store.data.model.HandsetAppItem
import app.handset.store.data.model.PriceEntry
import app.handset.store.data.model.TrustTier
import app.handset.store.data.model.UpgradeCategory
import app.handset.store.engine.DeviceScanReport
import java.text.NumberFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ReceiptLineType { MONEY, PRIVACY, BLOAT }

data class ReceiptOption(
    val appId: String,
    val label: String,
    val badge: String,
    val app: HandsetAppItem,
)

data class SavingsQuote(
    val amount: Double,
    val planBasis: String,
    val isOneTime: Boolean = false,
)

data class ReceiptLine(
    val triggerKey: String,
    val appId: String,
    val fromLabel: String,
    val toLabel: String,
    val type: ReceiptLineType,
    val payoffText: String,
    val basisText: String?,
    val priceKey: String?,
    val yearlySavings: Double?,
    val effortTag: String,
    val isUnofficial: Boolean,
    val isOneTime: Boolean = false,
    val excludedByUser: Boolean = false,
    val app: HandsetAppItem,
    val options: List<ReceiptOption> = emptyList(),
    val trackersAvoided: Int = 0,
) {
    val displayToLabel: String
        get() = if (isUnofficial && !toLabel.endsWith("*")) "$toLabel*" else toLabel
}

data class ReceiptResult(
    val lines: List<ReceiptLine>,
    val totalSavedYearly: Double,
    val currency: String,
    val hasUnofficial: Boolean,
    val includeUnofficialInTotal: Boolean,
    val diagnosis: String,
    val detectedBrand: String?,
    val detectedBrowserLabel: String? = null,
    val totalTrackersAvoided: Int = 0,
    val detectedSafeBloatCount: Int = 0,
    val alreadyUpgradedCount: Int = 0,
) {
    val activeLines: List<ReceiptLine>
        get() = lines.filterNot { it.excludedByUser }

    val hasOneTimeSavings: Boolean
        get() = activeLines.any {
            it.isOneTime && (it.yearlySavings ?: 0.0) > 0.0 && (includeUnofficialInTotal || !it.isUnofficial)
        }
}

data class QuizInput(
    val selectedApps: Set<String> = emptySet(),
    val browser: String? = null,
    val brand: String? = null,
)

object ReceiptEngine {

    private val REFERENCE_TODAY: LocalDate = LocalDate.of(2026, 12, 6)

    fun isPriceFresh(lastVerifiedDate: String): Boolean {
        return runCatching {
            val verified = LocalDate.parse(lastVerifiedDate)
            ChronoUnit.DAYS.between(verified, REFERENCE_TODAY) <= 90L
        }.getOrDefault(false)
    }

    fun computeSavingsDetail(price: PriceEntry?, currency: String): SavingsQuote? {
        if (price == null || !isPriceFresh(price.lastVerifiedDate)) return null
        val exact = price.currencies[currency]
        if (exact != null) {
            val yearly = exact.annual ?: (exact.monthly * 12.0)
            return SavingsQuote(amount = yearly, planBasis = exact.planBasis, isOneTime = exact.oneTime)
        }
        val usdFallback = price.currencies["USD"] ?: return null
        val usdYearly = usdFallback.annual ?: (usdFallback.monthly * 12.0)
        val converted = CurrencyCatalog.convertFromUsd(usdYearly, currency)
        return SavingsQuote(
            amount = converted,
            planBasis = "${usdFallback.planBasis} (~converted to $currency)",
            isOneTime = usdFallback.oneTime,
        )
    }

    fun computeSavings(price: PriceEntry?, currency: String): Pair<Double, String>? {
        return computeSavingsDetail(price, currency)?.let { it.amount to it.planBasis }
    }

    fun formatSavingsBadge(amount: Double, currency: String, isOneTime: Boolean): String {
        val money = formatMoney(amount, currency)
        return if (isOneTime) "SAVE $money (ONCE)" else "SAVE $money/YR"
    }

    fun formatSavingsInline(amount: Double, currency: String, isOneTime: Boolean): String {
        val money = formatMoney(amount, currency)
        return if (isOneTime) "Save $money (once)" else "Save $money/yr"
    }

    fun formatMoney(amount: Double, currency: String): String =
        CurrencyCatalog.format(amount, currency)

    fun recalculateTotals(receipt: ReceiptResult): ReceiptResult {
        val total = receipt.lines.sumOf { line ->
            if (line.excludedByUser) 0.0
            else {
                val yr = line.yearlySavings ?: 0.0
                if (receipt.includeUnofficialInTotal || !line.isUnofficial) yr else 0.0
            }
        }
        val trackers = receipt.lines.sumOf { if (it.excludedByUser) 0 else it.trackersAvoided }
        val hasUnofficial = receipt.lines.any { !it.excludedByUser && it.isUnofficial }
        return receipt.copy(
            totalSavedYearly = total,
            totalTrackersAvoided = trackers,
            hasUnofficial = hasUnofficial,
        )
    }

    fun toggleLineExclusion(receipt: ReceiptResult, triggerKey: String): ReceiptResult {
        val updated = receipt.lines.map { line ->
            if (line.triggerKey == triggerKey || line.appId == triggerKey) {
                line.copy(excludedByUser = !line.excludedByUser)
            } else line
        }
        return recalculateTotals(receipt.copy(lines = updated))
    }

    fun selectLineAlternative(
        receipt: ReceiptResult,
        triggerKey: String,
        chosenAppId: String,
        unexclude: Boolean = false,
    ): ReceiptResult {
        val updated = receipt.lines.map { line ->
            if (line.triggerKey != triggerKey) line
            else {
                val opt = line.options.firstOrNull { it.appId == chosenAppId } ?: return@map line
                val chosen = opt.app
                line.copy(
                    appId = chosen.id,
                    toLabel = chosen.name.removeSuffix("*").uppercase(Locale.ROOT),
                    isUnofficial = chosen.trustTier == TrustTier.UNOFFICIAL,
                    excludedByUser = if (unexclude) false else line.excludedByUser,
                    app = chosen,
                )
            }
        }
        return recalculateTotals(receipt.copy(lines = updated))
    }

    fun finalizeReceipt(draft: ReceiptResult): ReceiptResult {
        val finalizedLines = draft.lines.filterNot { it.excludedByUser }
        return recalculateTotals(draft.copy(lines = finalizedLines))
    }

    fun updateReceiptSettings(
        receipt: ReceiptResult,
        prices: Map<String, PriceEntry>,
        currency: String,
        includeUnofficial: Boolean,
    ): ReceiptResult {
        val updatedLines = receipt.lines.map { line ->
            if (line.type != ReceiptLineType.MONEY) line
            else {
                val key = line.priceKey ?: line.app.savingsKey ?: inferSavingsKey(line.app)
                val computed = computeSavingsDetail(key?.let { prices[it] }, currency)
                if (computed != null) {
                    line.copy(
                        yearlySavings = computed.amount,
                        basisText = computed.planBasis,
                        isOneTime = computed.isOneTime,
                        payoffText = formatSavingsBadge(computed.amount, currency, computed.isOneTime),
                    )
                } else {
                    line.copy(
                        yearlySavings = null,
                        isOneTime = false,
                        basisText = "Estimated for $currency",
                        payoffText = "SAVINGS VARY",
                    )
                }
            }
        }
        return recalculateTotals(
            receipt.copy(
                lines = updatedLines,
                currency = currency,
                includeUnofficialInTotal = includeUnofficial,
            ),
        )
    }

    fun computeUsdTotal(receipt: ReceiptResult, prices: Map<String, PriceEntry>): Double {
        if (receipt.currency.equals("USD", ignoreCase = true)) return receipt.totalSavedYearly
        return receipt.activeLines.sumOf { line ->
            if (!receipt.includeUnofficialInTotal && line.isUnofficial) 0.0
            else {
                val key = line.priceKey ?: line.app.savingsKey ?: inferSavingsKey(line.app)
                val usdQuote = computeSavingsDetail(key?.let { prices[it] }, "USD")?.amount
                usdQuote ?: line.yearlySavings?.let { CurrencyCatalog.convertToUsd(it, receipt.currency) } ?: 0.0
            }
        }
    }

    fun buildFromScanReport(
        report: DeviceScanReport,
        appsById: Map<String, HandsetAppItem>,
        prices: Map<String, PriceEntry>,
        diagnoses: Map<String, List<String>>,
        currency: String,
        includeUnofficial: Boolean,
    ): ReceiptResult {
        val quiz = QuizInput(
            selectedApps = report.subscriptionTriggers + report.trackerTriggers,
            browser = report.flaggedBrowserTrigger,
            brand = report.oemKey,
        )
        return buildInternal(
            quiz = quiz,
            appsById = appsById,
            prices = prices,
            diagnoses = diagnoses,
            currency = currency,
            includeUnofficial = includeUnofficial,
            alreadyUpgradedCount = report.alreadyUpgradedCount,
            detectedBrowserLabel = report.defaultBrowserLabel,
        )
    }

    fun buildFromQuiz(
        quiz: QuizInput,
        appsById: Map<String, HandsetAppItem>,
        prices: Map<String, PriceEntry>,
        diagnoses: Map<String, List<String>>,
        currency: String,
        includeUnofficial: Boolean,
    ): ReceiptResult = buildInternal(
        quiz = quiz,
        appsById = appsById,
        prices = prices,
        diagnoses = diagnoses,
        currency = currency,
        includeUnofficial = includeUnofficial,
        alreadyUpgradedCount = 0,
        detectedBrowserLabel = null,
    )

    private val TRACKER_SDK_COUNTS: Map<String, Int> = mapOf(
        "truecaller" to 11,
        "wps_office" to 9,
        "tiktok" to 7,
        "facebook" to 6,
        "reddit" to 6,
        "snapchat" to 6,
        "instagram" to 5,
        "pinterest" to 5,
        "twitter" to 5,
        "spotify" to 5,
        "yt_music" to 4,
        "apple_music" to 4,
        "audible" to 4,
        "poweramp" to 2,
        "edge" to 5,
        "youtube" to 4,
        "netflix" to 4,
        "hotstar" to 4,
        "sonyliv" to 5,
        "zee5" to 5,
        "chrome" to 4,
        "samsung" to 4,
        "chatgpt" to 4,
        "claude" to 3,
        "gemini" to 4,
        "canva" to 4,
        "duolingo" to 4,
        "photomath" to 4,
        "lightroom" to 4,
        "camscanner" to 4,
        "ticktick" to 4,
        "strava" to 4,
        "hevy" to 3,
        "ynab" to 4,
        "moon_reader" to 2,
        "tasker" to 2,
        "macrodroid" to 3,
        "gmail" to 3,
        "google_photos" to 3,
        "google_maps" to 3,
        "google_drive" to 3,
        "whatsapp" to 3,
        "discord" to 3,
        "prime_video" to 3,
        "solid_explorer" to 3,
        "fx_explorer" to 3,
        "file_manager" to 3,
        "smart_launcher" to 2,
        "nova_launcher" to 3,
        "niagara" to 2,
        "crunchyroll" to 4,
        "twitch" to 4,
        "xodo" to 3,
    )

    private fun buildInternal(
        quiz: QuizInput,
        appsById: Map<String, HandsetAppItem>,
        prices: Map<String, PriceEntry>,
        diagnoses: Map<String, List<String>>,
        currency: String,
        includeUnofficial: Boolean,
        alreadyUpgradedCount: Int,
        detectedBrowserLabel: String?,
    ): ReceiptResult {
        val lines = mutableListOf<ReceiptLine>()
        val seenTriggers = mutableSetOf<String>()
        var moneyCount = 0

        fun addMultiSwap(
            triggerKey: String,
            fromLabel: String,
            type: ReceiptLineType,
            candidates: List<Pair<String, String>>,
            fallbackPayoff: String,
            effortTag: String,
            priceKey: String? = null,
        ) {
            if (!seenTriggers.add(triggerKey)) return
            val opts = candidates.mapNotNull { (id, badge) ->
                val item = appsById[id] ?: return@mapNotNull null
                ReceiptOption(
                    appId = item.id,
                    label = item.name.removeSuffix("*"),
                    badge = badge,
                    app = item,
                )
            }.distinctBy { it.appId }

            val primary = opts.firstOrNull()?.app ?: return
            val isUnofficial = primary.trustTier == TrustTier.UNOFFICIAL

            var yearly: Double? = null
            var basis: String? = null
            var isOneTime = false
            var payoff = fallbackPayoff
            val resolvedPriceKey = priceKey ?: primary.savingsKey

            if (type == ReceiptLineType.MONEY) {
                moneyCount++
                val computed = computeSavingsDetail(resolvedPriceKey?.let { prices[it] }, currency)
                if (computed != null) {
                    yearly = computed.amount
                    basis = computed.planBasis
                    isOneTime = computed.isOneTime
                    payoff = formatSavingsBadge(computed.amount, currency, computed.isOneTime)
                } else {
                    payoff = "SAVINGS VARY"
                    basis = "Unverified for $currency"
                }
            }

            lines.add(
                ReceiptLine(
                    triggerKey = triggerKey,
                    appId = primary.id,
                    fromLabel = fromLabel,
                    toLabel = primary.name.removeSuffix("*").uppercase(Locale.ROOT),
                    type = type,
                    payoffText = payoff,
                    basisText = basis,
                    priceKey = resolvedPriceKey,
                    yearlySavings = yearly,
                    effortTag = effortTag,
                    isUnofficial = isUnofficial,
                    isOneTime = isOneTime,
                    app = primary,
                    options = opts,
                    trackersAvoided = TRACKER_SDK_COUNTS[triggerKey] ?: 3,
                ),
            )
        }

        // 1. Subscriptions & Paid Tiers (Pro-unlocking Morphe first, then Sheet FOSS alternatives)
        if ("youtube" in quiz.selectedApps) {
            addMultiSwap(
                "youtube", "YOUTUBE", ReceiptLineType.MONEY,
                listOf("youtube-revanced" to "MORPHE", "newpipe" to "OPEN SOURCE", "pipepipe" to "OPEN SOURCE"),
                "AD-FREE + SPONSORBLOCK", "Choose Morphe or FOSS", "youtube",
            )
        }
        if ("yt_music" in quiz.selectedApps) {
            addMultiSwap(
                "yt_music", "YOUTUBE MUSIC", ReceiptLineType.MONEY,
                listOf("yt-music-revanced" to "MORPHE", "outertune" to "OPEN SOURCE", "metrolist" to "OPEN SOURCE", "simpmusic" to "OPEN SOURCE"),
                "AD-FREE + BACKGROUND", "Choose Morphe or FOSS", "yt_music",
            )
        }
        if ("spotify" in quiz.selectedApps || "jiosaavn" in quiz.selectedApps) {
            addMultiSwap(
                "spotify", if ("jiosaavn" in quiz.selectedApps) "JIOSAAVN" else "SPOTIFY", ReceiptLineType.MONEY,
                listOf("yt-music-revanced" to "MORPHE", "outertune" to "OPEN SOURCE", "metrolist" to "OPEN SOURCE", "spotube" to "OPEN SOURCE", "simpmusic" to "OPEN SOURCE"),
                "ZERO AUDIO ADS", "Choose Morphe or FOSS", "spotify",
            )
        }
        if ("apple_music" in quiz.selectedApps) {
            addMultiSwap(
                "apple_music", "APPLE MUSIC", ReceiptLineType.MONEY,
                listOf("yt-music-revanced" to "MORPHE", "outertune" to "OPEN SOURCE", "metrolist" to "OPEN SOURCE"),
                "NO SUB NEEDED", "Choose Morphe or FOSS", "apple_music",
            )
        }
        if ("audible" in quiz.selectedApps) {
            addMultiSwap(
                "audible", "AUDIBLE", ReceiptLineType.MONEY,
                listOf("voice" to "OPEN SOURCE", "antennapod" to "OPEN SOURCE"),
                "OFFLINE AUDIOBOOKS", "Open Source", "audible",
            )
        }
        if ("poweramp" in quiz.selectedApps) {
            addMultiSwap(
                "poweramp", "POWERAMP PRO", ReceiptLineType.MONEY,
                listOf("auxio" to "OPEN SOURCE"),
                "MATERIAL LOCAL PLAYER", "Open Source", "poweramp",
            )
        }
        if ("netflix" in quiz.selectedApps) {
            addMultiSwap(
                "netflix", "NETFLIX", ReceiptLineType.MONEY,
                listOf("stremio-android" to "OPEN SOURCE", "cloudstream" to "OPEN SOURCE", "watchwave" to "COMMUNITY", "findroid" to "OPEN SOURCE", "jellyfin-android" to "OPEN SOURCE", "kodi" to "OPEN SOURCE"),
                "STREAM WITHOUT SUBS", "Open-source streaming", "netflix",
            )
        }
        if ("prime_video" in quiz.selectedApps) {
            addMultiSwap(
                "prime_video", "PRIME VIDEO", ReceiptLineType.MONEY,
                listOf("stremio-android" to "OPEN SOURCE", "cloudstream" to "OPEN SOURCE", "watchwave" to "COMMUNITY", "findroid" to "OPEN SOURCE", "jellyfin-android" to "OPEN SOURCE", "kodi" to "OPEN SOURCE"),
                "OWN YOUR LIBRARY", "Open-source streaming", "prime_video",
            )
        }
        if ("hotstar" in quiz.selectedApps) {
            addMultiSwap(
                "hotstar", "JIOHOTSTAR", ReceiptLineType.MONEY,
                listOf("cloudstream" to "OPEN SOURCE", "stremio-android" to "OPEN SOURCE", "watchwave" to "COMMUNITY", "kodi" to "OPEN SOURCE"),
                "STREAMS & LIVE CHANNELS", "Open-source streaming", "hotstar",
            )
        }
        if ("sonyliv" in quiz.selectedApps) {
            addMultiSwap(
                "sonyliv", "SONYLIV", ReceiptLineType.MONEY,
                listOf("cloudstream" to "OPEN SOURCE", "kodi" to "OPEN SOURCE"),
                "STREAMS WITHOUT SUBS", "Open-source streaming", "sonyliv",
            )
        }
        if ("zee5" in quiz.selectedApps) {
            addMultiSwap(
                "zee5", "ZEE5", ReceiptLineType.MONEY,
                listOf("cloudstream" to "OPEN SOURCE", "kodi" to "OPEN SOURCE"),
                "STREAMS WITHOUT SUBS", "Open-source streaming", "zee5",
            )
        }
        if ("crunchyroll" in quiz.selectedApps) {
            addMultiSwap(
                "crunchyroll", "CRUNCHYROLL", ReceiptLineType.MONEY,
                listOf("dantotsu" to "OPEN SOURCE", "aniyomi" to "OPEN SOURCE"),
                "AD-FREE ANIME · FREE", "Open-source anime", "crunchyroll",
            )
        }
        if ("twitch" in quiz.selectedApps) {
            addMultiSwap(
                "twitch", "TWITCH", ReceiptLineType.PRIVACY,
                listOf("xtra" to "OPEN SOURCE"),
                "AD-FREE STREAMS · BTTV", "Open Source",
            )
        }
        if ("chatgpt" in quiz.selectedApps) {
            addMultiSwap(
                "chatgpt", "CHATGPT", ReceiptLineType.MONEY,
                listOf("pocketpal-ai" to "OPEN SOURCE"),
                "PRIVATE LOCAL AI", "Open Source", "chatgpt",
            )
        }
        if ("claude" in quiz.selectedApps) {
            addMultiSwap(
                "claude", "CLAUDE", ReceiptLineType.MONEY,
                listOf("pocketpal-ai" to "OPEN SOURCE"),
                "PRIVATE LOCAL AI", "Open Source", "claude",
            )
        }
        if ("gemini" in quiz.selectedApps) {
            addMultiSwap(
                "gemini", "GEMINI", ReceiptLineType.MONEY,
                listOf("pocketpal-ai" to "OPEN SOURCE"),
                "PRIVATE LOCAL AI", "Open Source", "gemini",
            )
        }
        if ("canva" in quiz.selectedApps) {
            addMultiSwap(
                "canva", "CANVA", ReceiptLineType.MONEY,
                listOf("imagetoolbox" to "OPEN SOURCE"),
                "NO SUB DESIGN TOOLS", "Open Source", "canva",
            )
        }
        if ("wps_office" in quiz.selectedApps) {
            addMultiSwap(
                "wps_office", "WPS OFFICE", ReceiptLineType.MONEY,
                listOf("wps-office" to "MORPHE", "libreon" to "OPEN SOURCE", "fadocx" to "OPEN SOURCE"),
                "UNLOCK PRO · NO ADS", "Choose Morphe or Libreon", "wps_office",
            )
        }
        if ("truecaller" in quiz.selectedApps) {
            addMultiSwap(
                "truecaller", "TRUECALLER", ReceiptLineType.MONEY,
                listOf("trucaller-revanced" to "MORPHE", "spamblocker" to "OPEN SOURCE", "fossify-contacts" to "OPEN SOURCE"),
                "NO CONTACT HARVESTING", "Choose Morphe or FOSS", "truecaller",
            )
        }
        if ("smart_launcher" in quiz.selectedApps) {
            addMultiSwap(
                "smart_launcher", "SMART LAUNCHER 6", ReceiptLineType.MONEY,
                listOf("smart-launcher-revanced" to "MORPHE", "app.lawnchair" to "OPEN SOURCE", "kvaesitso" to "OPEN SOURCE"),
                "PRO UNLOCK · AD-FREE", "Choose Morphe or FOSS", "smart_launcher",
            )
        }
        if ("nova_launcher" in quiz.selectedApps) {
            addMultiSwap(
                "nova_launcher", "NOVA LAUNCHER PRIME", ReceiptLineType.MONEY,
                listOf("nova-launcher-revanced" to "MORPHE", "app.lawnchair" to "OPEN SOURCE", "kvaesitso" to "OPEN SOURCE"),
                "PRIME UNLOCK · NO TRACKERS", "Choose Morphe or FOSS", "nova_launcher",
            )
        }
        if ("niagara" in quiz.selectedApps) {
            addMultiSwap(
                "niagara", "NIAGARA LAUNCHER", ReceiptLineType.MONEY,
                listOf("niagara-revanced" to "MORPHE", "kvaesitso" to "OPEN SOURCE", "app.lawnchair" to "OPEN SOURCE"),
                "PRO UNLOCK · NO UPSELL", "Choose Morphe or FOSS", "niagara",
            )
        }
        if ("duolingo" in quiz.selectedApps) {
            addMultiSwap(
                "duolingo", "DUOLINGO", ReceiptLineType.MONEY,
                listOf("duolingo-revanced" to "MORPHE", "com.ichi2.anki" to "OPEN SOURCE"),
                "SUPER UNLOCKED", "Choose Morphe or FOSS", "duolingo",
            )
        }
        if ("photomath" in quiz.selectedApps) {
            addMultiSwap(
                "photomath", "PHOTOMATH", ReceiptLineType.MONEY,
                listOf("photomath-revanced" to "MORPHE"),
                "PLUS UNLOCKED", "Morphe Patch", "photomath",
            )
        }
        if ("lightroom" in quiz.selectedApps) {
            addMultiSwap(
                "lightroom", "LIGHTROOM", ReceiptLineType.MONEY,
                listOf("lightroom-revanced" to "MORPHE", "imagetoolbox" to "OPEN SOURCE"),
                "PRO EDITING · NO SUB", "Choose Morphe or FOSS", "lightroom",
            )
        }
        if ("strava" in quiz.selectedApps) {
            addMultiSwap(
                "strava", "STRAVA", ReceiptLineType.MONEY,
                listOf("strava-revanced" to "MORPHE", "opentracks" to "OPEN SOURCE", "fitotrack" to "OPEN SOURCE", "runnerup" to "OPEN SOURCE"),
                "PRO STATS · PRIVATE GPS", "Choose Morphe or FOSS", "strava",
            )
        }
        if ("hevy" in quiz.selectedApps) {
            addMultiSwap(
                "hevy", "HEVY", ReceiptLineType.MONEY,
                listOf("hevy-revanced" to "MORPHE", "fitotrack" to "OPEN SOURCE"),
                "PRO WORKOUTS · NO SUB", "Choose Morphe or FOSS", "hevy",
            )
        }
        if ("camscanner" in quiz.selectedApps || "adobe_scan" in quiz.selectedApps) {
            addMultiSwap(
                "camscanner", if ("adobe_scan" in quiz.selectedApps) "ADOBE SCAN" else "CAMSCANNER", ReceiptLineType.MONEY,
                listOf("camscanner-revanced" to "MORPHE", "oss-documentscanner" to "OPEN SOURCE", "makeacopy" to "OPEN SOURCE"),
                "OFFLINE OCR PDF · NO SUB", "Choose Morphe or FOSS",
                if ("adobe_scan" in quiz.selectedApps) "adobe_scan" else "camscanner",
            )
        }
        if ("ticktick" in quiz.selectedApps) {
            addMultiSwap(
                "ticktick", "TICKTICK", ReceiptLineType.MONEY,
                listOf("ticktick-revanced" to "MORPHE", "tasks-org" to "OPEN SOURCE", "super-productivity" to "OPEN SOURCE", "loop-habit-tracker" to "OPEN SOURCE"),
                "PRO TASKS · NO SUB", "Choose Morphe or FOSS", "ticktick",
            )
        }
        if ("xodo" in quiz.selectedApps) {
            addMultiSwap(
                "xodo", "XODO PDF", ReceiptLineType.MONEY,
                listOf("xodo-revanced" to "MORPHE", "mj-pdf" to "OPEN SOURCE", "librera-reader" to "OPEN SOURCE", "koreader" to "OPEN SOURCE"),
                "PRO TOOLS · NO PAYWALL", "Choose Morphe or FOSS", "xodo",
            )
        }
        if ("ynab" in quiz.selectedApps) {
            addMultiSwap(
                "ynab", "YNAB / BUDGET", ReceiptLineType.MONEY,
                listOf("cashew" to "OPEN SOURCE"),
                "PRIVATE EXPENSE TRACKER", "Open Source", "ynab",
            )
        }
        if ("moon_reader" in quiz.selectedApps) {
            addMultiSwap(
                "moon_reader", "MOON+ / READERA PRO", ReceiptLineType.MONEY,
                listOf("koreader" to "OPEN SOURCE", "librera-reader" to "OPEN SOURCE"),
                "PRO EBOOK TOOLS · FREE", "Open Source", "moon_reader",
            )
        }
        if ("tasker" in quiz.selectedApps) {
            addMultiSwap(
                "tasker", "TASKER PRO", ReceiptLineType.MONEY,
                listOf("tasker-revanced" to "MORPHE"),
                "PRO AUTOMATION", "Morphe Patch", "tasker",
            )
        }
        if ("macrodroid" in quiz.selectedApps) {
            addMultiSwap(
                "macrodroid", "MACRODROID PRO", ReceiptLineType.MONEY,
                listOf("macrodroid-revanced" to "MORPHE"),
                "PRO AUTOMATION", "Morphe Patch", "macrodroid",
            )
        }
        if ("solid_explorer" in quiz.selectedApps) {
            addMultiSwap(
                "solid_explorer", "SOLID EXPLORER PRO", ReceiptLineType.MONEY,
                listOf("soild-explorer-revanced" to "MORPHE", "material-files" to "OPEN SOURCE", "amaze-file-manager" to "OPEN SOURCE", "fossify-file-manager" to "OPEN SOURCE"),
                "FULL UNLOCK · AD-FREE FILES", "Choose Morphe or FOSS", "solid_explorer",
            )
        }
        if ("fx_explorer" in quiz.selectedApps) {
            addMultiSwap(
                "fx_explorer", "FX FILE EXPLORER+", ReceiptLineType.MONEY,
                listOf("fx-file-explorer-indrastorms" to "MORPHE", "material-files" to "OPEN SOURCE", "amaze-file-manager" to "OPEN SOURCE", "fossify-file-manager" to "OPEN SOURCE"),
                "PLUS KEY · AD-FREE FILES", "Choose Morphe or FOSS", "fx_explorer",
            )
        }
        if ("file_manager" in quiz.selectedApps) {
            addMultiSwap(
                "file_manager", "ARCHIVE / FILE TOOL", ReceiptLineType.PRIVACY,
                listOf("rar-revanced" to "MORPHE", "material-files" to "OPEN SOURCE", "amaze-file-manager" to "OPEN SOURCE", "fossify-file-manager" to "OPEN SOURCE"),
                "AD-FREE FILES & ARCHIVES", "Choose Morphe or FOSS",
            )
        }

        // 2. Browsers, Social Privacy (Piko/Morphe) & Google Lock-In
        when (quiz.browser) {
            "chrome" -> addMultiSwap(
                "chrome", "CHROME", ReceiptLineType.PRIVACY,
                listOf("brave" to "RECOMMENDED", "cromite" to "OPEN SOURCE", "ironfox" to "OPEN SOURCE"),
                "NO AD TRACKING", "Choose Browser",
            )
            "samsung" -> addMultiSwap(
                "samsung", "SAMSUNG BROWSER", ReceiptLineType.PRIVACY,
                listOf("cromite" to "RECOMMENDED", "brave" to "RECOMMENDED", "ironfox" to "OPEN SOURCE"),
                "ADBLOCK + ANTI-FINGERPRINT", "Choose Browser",
            )
            "edge" -> addMultiSwap(
                "edge", "EDGE", ReceiptLineType.PRIVACY,
                listOf("brave" to "RECOMMENDED", "cromite" to "OPEN SOURCE", "ironfox" to "OPEN SOURCE"),
                "NO TELEMETRY SIDEBARS", "Choose Browser",
            )
        }
        if ("instagram" in quiz.selectedApps) {
            addMultiSwap(
                "instagram", "INSTAGRAM", ReceiptLineType.PRIVACY,
                listOf("instagram-piko" to "MORPHE", "rethink-app" to "FIREWALL"),
                "AD-FREE FEED · TRACKERS BLOCKED", "Choose Morphe or Firewall",
            )
        }
        if ("facebook" in quiz.selectedApps) {
            addMultiSwap(
                "facebook", "FACEBOOK", ReceiptLineType.PRIVACY,
                listOf("facebook-revanced" to "MORPHE", "nobook" to "OPEN SOURCE"),
                "AD-FREE · NO TRACKERS", "Choose Morphe or FOSS",
            )
        }
        if ("reddit" in quiz.selectedApps) {
            addMultiSwap(
                "reddit", "REDDIT", ReceiptLineType.PRIVACY,
                listOf("reddit-revanced" to "MORPHE", "ml.docilealligator.infinityforreddit" to "OPEN SOURCE"),
                "AD-FREE FEED · NO NAGS", "Choose Morphe or FOSS",
            )
        }
        if ("pinterest" in quiz.selectedApps) {
            addMultiSwap(
                "pinterest", "PINTEREST", ReceiptLineType.PRIVACY,
                listOf("pinterest-morphe" to "MORPHE", "rethink-app" to "FIREWALL"),
                "NO SPONSORED PINS", "Choose Morphe or Firewall",
            )
        }
        if ("twitter" in quiz.selectedApps) {
            addMultiSwap(
                "twitter", "X / TWITTER", ReceiptLineType.PRIVACY,
                listOf("twitter-revanced" to "PIKO", "bluesky" to "OPEN SOURCE", "pachli" to "OPEN SOURCE", "mastodon" to "OPEN SOURCE"),
                "PIKO AD-FREE · OPEN FEEDS", "Choose Piko or FOSS",
            )
        }
        if ("tiktok" in quiz.selectedApps) {
            addMultiSwap(
                "tiktok", "TIKTOK", ReceiptLineType.PRIVACY,
                listOf("tiktok-revanced" to "MORPHE", "rethink-app" to "FIREWALL"),
                "NO ADS OR WATERMARKS", "Choose Morphe or Firewall",
            )
        }
        if ("discord" in quiz.selectedApps) {
            addMultiSwap(
                "discord", "DISCORD", ReceiptLineType.PRIVACY,
                listOf("discord-revanced" to "MORPHE", "rethink-app" to "FIREWALL"),
                "MORPHE PATCHES · CLEANER", "Choose Morphe or Firewall",
            )
        }
        if ("whatsapp" in quiz.selectedApps) {
            addMultiSwap(
                "whatsapp", "WHATSAPP", ReceiptLineType.PRIVACY,
                listOf("signal-android" to "OPEN SOURCE", "telegram-revanced" to "MORPHE", "io.element.android.x" to "OPEN SOURCE"),
                "E2E PRIVATE MESSAGING", "Choose FOSS or Morphe",
            )
        }
        if ("google_photos" in quiz.selectedApps) {
            addMultiSwap(
                "google_photos", "GOOGLE PHOTOS", ReceiptLineType.PRIVACY,
                listOf("google-photos-revanced" to "MORPHE", "io.ente.photos.independent" to "OPEN SOURCE", "app.alextran.immich" to "OPEN SOURCE"),
                "E2E OR UNLIMITED BACKUP", "Choose Morphe or FOSS",
            )
        }
        if ("gmail" in quiz.selectedApps) {
            addMultiSwap(
                "gmail", "GMAIL", ReceiptLineType.PRIVACY,
                listOf("proton-mail-revanced" to "MORPHE", "tutanota" to "OPEN SOURCE", "thunderbird-android" to "OPEN SOURCE", "fairemail" to "OPEN SOURCE"),
                "ENCRYPTED · NO AD TRACKING", "Choose Morphe or FOSS",
            )
        }
        if ("google_drive" in quiz.selectedApps) {
            addMultiSwap(
                "google_drive", "GOOGLE DRIVE & DOCS", ReceiptLineType.PRIVACY,
                listOf("nextcloud" to "OPEN SOURCE", "libreon" to "OPEN SOURCE", "cryptomator" to "OPEN SOURCE"),
                "PRIVATE CLOUD & LOCAL DOCS", "Open Source",
            )
        }
        if ("google_maps" in quiz.selectedApps) {
            addMultiSwap(
                "google_maps", "GOOGLE MAPS", ReceiptLineType.PRIVACY,
                listOf("organic-maps" to "OPEN SOURCE", "mapy-revanced" to "MORPHE"),
                "OFFLINE · ZERO TRACKING", "Choose FOSS or Morphe",
            )
        }

        val total = lines.sumOf { line ->
            val yr = line.yearlySavings ?: 0.0
            if (includeUnofficial || !line.isUnofficial) yr else 0.0
        }
        val hasUnofficial = lines.any { it.isUnofficial }

        val diagKey = when {
            lines.isEmpty() || (alreadyUpgradedCount >= 2 && lines.size <= 1) -> "almost_nothing"
            moneyCount >= 3 -> "3plus_subs"
            quiz.browser == "chrome" -> "chrome"
            "google_photos" in quiz.selectedApps -> "google_photos"
            "truecaller" in quiz.selectedApps -> "truecaller"
            quiz.brand != null && diagnoses.containsKey(quiz.brand) -> quiz.brand
            total == 0.0 && lines.isNotEmpty() -> "zero_savings"
            else -> "almost_nothing"
        }
        val pool = diagnoses[diagKey].orEmpty()
        val seed = "${quiz.brand}|${quiz.browser}|${quiz.selectedApps.sorted().joinToString(",")}|$alreadyUpgradedCount"
        val totalTrackers = lines.sumOf { it.trackersAvoided }
        val diag = if (pool.isNotEmpty()) pool[abs(seed.hashCode()) % pool.size] else "Time to reclaim your phone."

        return ReceiptResult(
            lines = lines,
            totalSavedYearly = total,
            currency = currency,
            hasUnofficial = hasUnofficial,
            includeUnofficialInTotal = includeUnofficial,
            diagnosis = diag,
            detectedBrand = quiz.brand,
            detectedBrowserLabel = detectedBrowserLabel,
            totalTrackersAvoided = totalTrackers,
            detectedSafeBloatCount = 0,
            alreadyUpgradedCount = alreadyUpgradedCount,
        )
    }

    fun buildFromPlanApps(
        planApps: List<HandsetAppItem>,
        prices: Map<String, PriceEntry>,
        diagnoses: Map<String, List<String>>,
        currency: String,
        includeUnofficial: Boolean,
    ): ReceiptResult {
        var moneyCount = 0
        val lines = planApps.map { app ->
            val key = app.savingsKey ?: inferSavingsKey(app)
            val computed = computeSavingsDetail(key?.let { prices[it] }, currency)
            val isMoney = computed != null
            if (isMoney) moneyCount++
            val type = when {
                isMoney -> ReceiptLineType.MONEY
                app.upgradeCategory == UpgradeCategory.PRIVACY || app.upgradeCategory == UpgradeCategory.DEGOOGLE -> ReceiptLineType.PRIVACY
                else -> ReceiptLineType.BLOAT
            }
            val payoff = if (computed != null) {
                formatSavingsBadge(computed.amount, currency, computed.isOneTime)
            } else if (type == ReceiptLineType.PRIVACY) {
                "PRIVACY UPGRADE"
            } else {
                "AD-FREE"
            }
            val trackerKey = key
                ?: TRACKER_SDK_COUNTS.keys.firstOrNull { k ->
                    app.replacesLabel.contains(k.replace("_", " "), ignoreCase = true) ||
                        app.id.contains(k.replace("_", "-"), ignoreCase = true)
                }
            val trackers = trackerKey?.let { TRACKER_SDK_COUNTS[it] } ?: 3
            ReceiptLine(
                triggerKey = app.id,
                appId = app.id,
                fromLabel = app.replacesLabel.ifBlank { "LEGACY APP" }.uppercase(Locale.ROOT),
                toLabel = app.name.removeSuffix("*").uppercase(Locale.ROOT),
                type = type,
                payoffText = payoff,
                basisText = computed?.planBasis,
                priceKey = key,
                yearlySavings = computed?.amount,
                effortTag = app.effort.badge,
                isUnofficial = app.trustTier == TrustTier.UNOFFICIAL,
                isOneTime = computed?.isOneTime == true,
                app = app,
                trackersAvoided = trackers,
            )
        }

        val total = lines.sumOf { line ->
            val yr = line.yearlySavings ?: 0.0
            if (includeUnofficial || !line.isUnofficial) yr else 0.0
        }
        val totalTrackers = lines.sumOf { it.trackersAvoided }
        val hasUnofficial = lines.any { it.isUnofficial }
        val diagKey = when {
            moneyCount >= 3 -> "3plus_subs"
            total == 0.0 && lines.isNotEmpty() -> "zero_savings"
            lines.isNotEmpty() -> "pixel"
            else -> "almost_nothing"
        }
        val pool = diagnoses[diagKey].orEmpty()
        val seed = planApps.joinToString(",") { it.id }
        val diag = if (pool.isNotEmpty()) pool[abs(seed.hashCode()) % pool.size] else "Your current upgrade plan."

        return ReceiptResult(
            lines = lines,
            totalSavedYearly = total,
            currency = currency,
            hasUnofficial = hasUnofficial,
            includeUnofficialInTotal = includeUnofficial,
            diagnosis = diag,
            detectedBrand = null,
            totalTrackersAvoided = totalTrackers,
        )
    }

    private fun inferSavingsKey(app: HandsetAppItem): String? {
        if (app.id in setOf("disney-plus-revanced", "prime-video-revanced", "crunchyroll-revanced", "twitch-revanced")) {
            return null
        }
        val hay = "${app.id} ${app.replacesLabel} ${app.packageName}".lowercase(Locale.ROOT)
        return when {
            "youtube" in hay && "music" !in hay -> "youtube"
            "yt-music" in hay || "youtube music" in hay -> "yt_music"
            "outertune" in hay || "metrolist" in hay || "spotify" in hay || "jiosaavn" in hay || "spotube" in hay || "simpmusic" in hay -> "spotify"
            "auxio" in hay -> "poweramp"
            "dantotsu" in hay || "aniyomi" in hay -> "crunchyroll"
            "netflix" in hay || "stremio" in hay || "cloudstream" in hay || "watchwave" in hay || "nuvio" in hay || "findroid" in hay || "kodi" in hay -> "netflix"
            "prime" in hay && "nova" !in hay -> "prime_video"
            "hotstar" in hay -> "hotstar"
            "smart-launcher" in hay || "smart launcher" in hay -> "smart_launcher"
            "nova-launcher" in hay || "nova launcher" in hay -> "nova_launcher"
            "niagara" in hay -> "niagara"
            "soild-explorer" in hay || "solid explorer" in hay -> "solid_explorer"
            "fx-file-explorer" in hay || "nextapp.fx" in hay -> "fx_explorer"
            "pocketpal" in hay -> "chatgpt"
            "cashew" in hay -> "ynab"
            "koreader" in hay || "librera" in hay -> "moon_reader"
            "camscanner" in hay || "adobe scan" in hay || "documentscanner" in hay -> "camscanner"
            "google photos" in hay || "google-photos" in hay || "ente" in hay || "immich" in hay -> "google_one"
            "wps" in hay -> "wps_office"
            "truecaller" in hay || "trucaller" in hay || "spamblocker" in hay -> "truecaller"
            "photomath" in hay -> "photomath"
            "duolingo" in hay -> "duolingo"
            "lightroom" in hay -> "lightroom"
            "hevy" in hay -> "hevy"
            "strava" in hay || "opentracks" in hay || "fitotrack" in hay || "runnerup" in hay -> "strava"
            "ticktick" in hay || "tasks.org" in hay || "super productivity" in hay -> "ticktick"
            "xodo" in hay || "mj-pdf" in hay -> "xodo"
            "sd-maid" in hay -> "sd_maid"
            "tasker" in hay -> "tasker"
            "macrodroid" in hay -> "macrodroid"
            else -> null
        }
    }

    fun encodeShareUri(apps: List<HandsetAppItem>): String {
        val codes = apps.map { it.shortCode.ifBlank { it.id } }
        return "handset://plan/v1=${codes.joinToString(".")}"
    }

    fun decodeShareUri(uriString: String, allApps: List<HandsetAppItem>): List<HandsetAppItem> {
        val raw = uriString.substringAfter("v1=", "")
        if (raw.isBlank()) return emptyList()
        val byCode = allApps.filter { it.shortCode.isNotBlank() }.associateBy { it.shortCode }
        val byId = allApps.associateBy { it.id }
        return raw.split(".").mapNotNull { token -> byCode[token] ?: byId[token] }
    }
}
