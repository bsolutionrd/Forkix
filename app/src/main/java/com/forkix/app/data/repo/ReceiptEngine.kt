package com.forkix.app.data.repo

import com.forkix.app.data.model.CurrencyCatalog
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.PriceEntry
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.model.UpgradeCategory
import com.forkix.app.engine.DeviceScanReport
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
    val app: ForkixAppItem,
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
    val app: ForkixAppItem,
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
            planBasis = "${usdFallback.planBasis} (~convertido a $currency)",
            isOneTime = usdFallback.oneTime,
        )
    }

    fun computeSavings(price: PriceEntry?, currency: String): Pair<Double, String>? {
        return computeSavingsDetail(price, currency)?.let { it.amount to it.planBasis }
    }

    fun formatSavingsBadge(amount: Double, currency: String, isOneTime: Boolean): String {
        val money = formatMoney(amount, currency)
        return if (isOneTime) "AHORRA $money (ÚNICO)" else "AHORRA $money/AÑO"
    }

    fun formatSavingsInline(amount: Double, currency: String, isOneTime: Boolean): String {
        val money = formatMoney(amount, currency)
        return if (isOneTime) "Ahorra $money (único)" else "Ahorra $money/año"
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
                        basisText = "Estimado para $currency",
                        payoffText = "AHORRO VARIABLE",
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
        appsById: Map<String, ForkixAppItem>,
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
        appsById: Map<String, ForkixAppItem>,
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
        appsById: Map<String, ForkixAppItem>,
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
                    payoff = "AHORRO VARIABLE"
                    basis = "Sin verificar para $currency"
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
                listOf("youtube-revanced" to "MORPHE", "newpipe" to "CÓDIGO ABIERTO", "pipepipe" to "CÓDIGO ABIERTO"),
                "SIN ANUNCIOS + SPONSORBLOCK", "Elige Morphe o código abierto", "youtube",
            )
        }
        if ("yt_music" in quiz.selectedApps) {
            addMultiSwap(
                "yt_music", "YOUTUBE MUSIC", ReceiptLineType.MONEY,
                listOf("yt-music-revanced" to "MORPHE", "outertune" to "CÓDIGO ABIERTO", "metrolist" to "CÓDIGO ABIERTO", "simpmusic" to "CÓDIGO ABIERTO"),
                "SIN ANUNCIOS + SEGUNDO PLANO", "Elige Morphe o código abierto", "yt_music",
            )
        }
        if ("spotify" in quiz.selectedApps || "jiosaavn" in quiz.selectedApps) {
            addMultiSwap(
                "spotify", if ("jiosaavn" in quiz.selectedApps) "JIOSAAVN" else "SPOTIFY", ReceiptLineType.MONEY,
                listOf("yt-music-revanced" to "MORPHE", "outertune" to "CÓDIGO ABIERTO", "metrolist" to "CÓDIGO ABIERTO", "spotube" to "CÓDIGO ABIERTO", "simpmusic" to "CÓDIGO ABIERTO"),
                "SIN ANUNCIOS DE AUDIO", "Elige Morphe o código abierto", "spotify",
            )
        }
        if ("apple_music" in quiz.selectedApps) {
            addMultiSwap(
                "apple_music", "APPLE MUSIC", ReceiptLineType.MONEY,
                listOf("yt-music-revanced" to "MORPHE", "outertune" to "CÓDIGO ABIERTO", "metrolist" to "CÓDIGO ABIERTO"),
                "SIN SUSCRIPCIÓN", "Elige Morphe o código abierto", "apple_music",
            )
        }
        if ("audible" in quiz.selectedApps) {
            addMultiSwap(
                "audible", "AUDIBLE", ReceiptLineType.MONEY,
                listOf("voice" to "CÓDIGO ABIERTO", "antennapod" to "CÓDIGO ABIERTO"),
                "AUDIOLIBROS SIN CONEXIÓN", "Código abierto", "audible",
            )
        }
        if ("poweramp" in quiz.selectedApps) {
            addMultiSwap(
                "poweramp", "POWERAMP PRO", ReceiptLineType.MONEY,
                listOf("auxio" to "CÓDIGO ABIERTO"),
                "REPRODUCTOR LOCAL MATERIAL", "Código abierto", "poweramp",
            )
        }
        if ("netflix" in quiz.selectedApps) {
            addMultiSwap(
                "netflix", "NETFLIX", ReceiptLineType.MONEY,
                listOf("stremio-android" to "CÓDIGO ABIERTO", "cloudstream" to "CÓDIGO ABIERTO", "watchwave" to "COMUNIDAD", "findroid" to "CÓDIGO ABIERTO", "jellyfin-android" to "CÓDIGO ABIERTO", "kodi" to "CÓDIGO ABIERTO"),
                "STREAMING SIN SUSCRIPCIÓN", "Streaming de código abierto", "netflix",
            )
        }
        if ("prime_video" in quiz.selectedApps) {
            addMultiSwap(
                "prime_video", "PRIME VIDEO", ReceiptLineType.MONEY,
                listOf("stremio-android" to "CÓDIGO ABIERTO", "cloudstream" to "CÓDIGO ABIERTO", "watchwave" to "COMUNIDAD", "findroid" to "CÓDIGO ABIERTO", "jellyfin-android" to "CÓDIGO ABIERTO", "kodi" to "CÓDIGO ABIERTO"),
                "TU BIBLIOTECA, TUYA", "Streaming de código abierto", "prime_video",
            )
        }
        if ("hotstar" in quiz.selectedApps) {
            addMultiSwap(
                "hotstar", "JIOHOTSTAR", ReceiptLineType.MONEY,
                listOf("cloudstream" to "CÓDIGO ABIERTO", "stremio-android" to "CÓDIGO ABIERTO", "watchwave" to "COMUNIDAD", "kodi" to "CÓDIGO ABIERTO"),
                "STREAMING Y CANALES EN VIVO", "Streaming de código abierto", "hotstar",
            )
        }
        if ("sonyliv" in quiz.selectedApps) {
            addMultiSwap(
                "sonyliv", "SONYLIV", ReceiptLineType.MONEY,
                listOf("cloudstream" to "CÓDIGO ABIERTO", "kodi" to "CÓDIGO ABIERTO"),
                "STREAMING SIN SUSCRIPCIÓN", "Streaming de código abierto", "sonyliv",
            )
        }
        if ("zee5" in quiz.selectedApps) {
            addMultiSwap(
                "zee5", "ZEE5", ReceiptLineType.MONEY,
                listOf("cloudstream" to "CÓDIGO ABIERTO", "kodi" to "CÓDIGO ABIERTO"),
                "STREAMING SIN SUSCRIPCIÓN", "Streaming de código abierto", "zee5",
            )
        }
        if ("crunchyroll" in quiz.selectedApps) {
            addMultiSwap(
                "crunchyroll", "CRUNCHYROLL", ReceiptLineType.MONEY,
                listOf("dantotsu" to "CÓDIGO ABIERTO", "aniyomi" to "CÓDIGO ABIERTO"),
                "ANIME SIN ANUNCIOS · GRATIS", "Anime de código abierto", "crunchyroll",
            )
        }
        if ("twitch" in quiz.selectedApps) {
            addMultiSwap(
                "twitch", "TWITCH", ReceiptLineType.PRIVACY,
                listOf("xtra" to "CÓDIGO ABIERTO"),
                "STREAMING SIN ANUNCIOS · BTTV", "Código abierto",
            )
        }
        if ("chatgpt" in quiz.selectedApps) {
            addMultiSwap(
                "chatgpt", "CHATGPT", ReceiptLineType.MONEY,
                listOf("pocketpal-ai" to "CÓDIGO ABIERTO"),
                "IA LOCAL PRIVADA", "Código abierto", "chatgpt",
            )
        }
        if ("claude" in quiz.selectedApps) {
            addMultiSwap(
                "claude", "CLAUDE", ReceiptLineType.MONEY,
                listOf("pocketpal-ai" to "CÓDIGO ABIERTO"),
                "IA LOCAL PRIVADA", "Código abierto", "claude",
            )
        }
        if ("gemini" in quiz.selectedApps) {
            addMultiSwap(
                "gemini", "GEMINI", ReceiptLineType.MONEY,
                listOf("pocketpal-ai" to "CÓDIGO ABIERTO"),
                "IA LOCAL PRIVADA", "Código abierto", "gemini",
            )
        }
        if ("canva" in quiz.selectedApps) {
            addMultiSwap(
                "canva", "CANVA", ReceiptLineType.MONEY,
                listOf("imagetoolbox" to "CÓDIGO ABIERTO"),
                "DISEÑO SIN SUSCRIPCIÓN", "Código abierto", "canva",
            )
        }
        if ("wps_office" in quiz.selectedApps) {
            addMultiSwap(
                "wps_office", "WPS OFFICE", ReceiptLineType.MONEY,
                listOf("wps-office" to "MORPHE", "libreon" to "CÓDIGO ABIERTO", "fadocx" to "CÓDIGO ABIERTO"),
                "PRO DESBLOQUEADO · SIN ANUNCIOS", "Elige Morphe o Libreon", "wps_office",
            )
        }
        if ("truecaller" in quiz.selectedApps) {
            addMultiSwap(
                "truecaller", "TRUECALLER", ReceiptLineType.MONEY,
                listOf("trucaller-revanced" to "MORPHE", "spamblocker" to "CÓDIGO ABIERTO", "fossify-contacts" to "CÓDIGO ABIERTO"),
                "SIN RECOLECTAR CONTACTOS", "Elige Morphe o código abierto", "truecaller",
            )
        }
        if ("smart_launcher" in quiz.selectedApps) {
            addMultiSwap(
                "smart_launcher", "SMART LAUNCHER 6", ReceiptLineType.MONEY,
                listOf("smart-launcher-revanced" to "MORPHE", "app.lawnchair" to "CÓDIGO ABIERTO", "kvaesitso" to "CÓDIGO ABIERTO"),
                "PRO DESBLOQUEADO · SIN ANUNCIOS", "Elige Morphe o código abierto", "smart_launcher",
            )
        }
        if ("nova_launcher" in quiz.selectedApps) {
            addMultiSwap(
                "nova_launcher", "NOVA LAUNCHER PRIME", ReceiptLineType.MONEY,
                listOf("nova-launcher-revanced" to "MORPHE", "app.lawnchair" to "CÓDIGO ABIERTO", "kvaesitso" to "CÓDIGO ABIERTO"),
                "PRIME DESBLOQUEADO · SIN RASTREADORES", "Elige Morphe o código abierto", "nova_launcher",
            )
        }
        if ("niagara" in quiz.selectedApps) {
            addMultiSwap(
                "niagara", "NIAGARA LAUNCHER", ReceiptLineType.MONEY,
                listOf("niagara-revanced" to "MORPHE", "kvaesitso" to "CÓDIGO ABIERTO", "app.lawnchair" to "CÓDIGO ABIERTO"),
                "PRO DESBLOQUEADO · SIN VENTA EXTRA", "Elige Morphe o código abierto", "niagara",
            )
        }
        if ("duolingo" in quiz.selectedApps) {
            addMultiSwap(
                "duolingo", "DUOLINGO", ReceiptLineType.MONEY,
                listOf("duolingo-revanced" to "MORPHE", "com.ichi2.anki" to "CÓDIGO ABIERTO"),
                "SUPER DESBLOQUEADO", "Elige Morphe o código abierto", "duolingo",
            )
        }
        if ("photomath" in quiz.selectedApps) {
            addMultiSwap(
                "photomath", "PHOTOMATH", ReceiptLineType.MONEY,
                listOf("photomath-revanced" to "MORPHE"),
                "PLUS DESBLOQUEADO", "Parche Morphe", "photomath",
            )
        }
        if ("lightroom" in quiz.selectedApps) {
            addMultiSwap(
                "lightroom", "LIGHTROOM", ReceiptLineType.MONEY,
                listOf("lightroom-revanced" to "MORPHE", "imagetoolbox" to "CÓDIGO ABIERTO"),
                "EDICIÓN PRO · SIN SUSCRIPCIÓN", "Elige Morphe o código abierto", "lightroom",
            )
        }
        if ("strava" in quiz.selectedApps) {
            addMultiSwap(
                "strava", "STRAVA", ReceiptLineType.MONEY,
                listOf("strava-revanced" to "MORPHE", "opentracks" to "CÓDIGO ABIERTO", "fitotrack" to "CÓDIGO ABIERTO", "runnerup" to "CÓDIGO ABIERTO"),
                "ESTADÍSTICAS PRO · GPS PRIVADO", "Elige Morphe o código abierto", "strava",
            )
        }
        if ("hevy" in quiz.selectedApps) {
            addMultiSwap(
                "hevy", "HEVY", ReceiptLineType.MONEY,
                listOf("hevy-revanced" to "MORPHE", "fitotrack" to "CÓDIGO ABIERTO"),
                "ENTRENOS PRO · SIN SUSCRIPCIÓN", "Elige Morphe o código abierto", "hevy",
            )
        }
        if ("camscanner" in quiz.selectedApps || "adobe_scan" in quiz.selectedApps) {
            addMultiSwap(
                "camscanner", if ("adobe_scan" in quiz.selectedApps) "ADOBE SCAN" else "CAMSCANNER", ReceiptLineType.MONEY,
                listOf("camscanner-revanced" to "MORPHE", "oss-documentscanner" to "CÓDIGO ABIERTO", "makeacopy" to "CÓDIGO ABIERTO"),
                "OCR PDF SIN CONEXIÓN · SIN SUSCRIPCIÓN", "Elige Morphe o código abierto",
                if ("adobe_scan" in quiz.selectedApps) "adobe_scan" else "camscanner",
            )
        }
        if ("ticktick" in quiz.selectedApps) {
            addMultiSwap(
                "ticktick", "TICKTICK", ReceiptLineType.MONEY,
                listOf("ticktick-revanced" to "MORPHE", "tasks-org" to "CÓDIGO ABIERTO", "super-productivity" to "CÓDIGO ABIERTO", "loop-habit-tracker" to "CÓDIGO ABIERTO"),
                "TAREAS PRO · SIN SUSCRIPCIÓN", "Elige Morphe o código abierto", "ticktick",
            )
        }
        if ("xodo" in quiz.selectedApps) {
            addMultiSwap(
                "xodo", "XODO PDF", ReceiptLineType.MONEY,
                listOf("xodo-revanced" to "MORPHE", "mj-pdf" to "CÓDIGO ABIERTO", "librera-reader" to "CÓDIGO ABIERTO", "koreader" to "CÓDIGO ABIERTO"),
                "HERRAMIENTAS PRO · SIN MURO DE PAGO", "Elige Morphe o código abierto", "xodo",
            )
        }
        if ("ynab" in quiz.selectedApps) {
            addMultiSwap(
                "ynab", "YNAB / PRESUPUESTO", ReceiptLineType.MONEY,
                listOf("cashew" to "CÓDIGO ABIERTO"),
                "GASTOS PRIVADOS", "Código abierto", "ynab",
            )
        }
        if ("moon_reader" in quiz.selectedApps) {
            addMultiSwap(
                "moon_reader", "MOON+ / READERA PRO", ReceiptLineType.MONEY,
                listOf("koreader" to "CÓDIGO ABIERTO", "librera-reader" to "CÓDIGO ABIERTO"),
                "EBOOKS PRO · GRATIS", "Código abierto", "moon_reader",
            )
        }
        if ("tasker" in quiz.selectedApps) {
            addMultiSwap(
                "tasker", "TASKER PRO", ReceiptLineType.MONEY,
                listOf("tasker-revanced" to "MORPHE"),
                "AUTOMATIZACIÓN PRO", "Parche Morphe", "tasker",
            )
        }
        if ("macrodroid" in quiz.selectedApps) {
            addMultiSwap(
                "macrodroid", "MACRODROID PRO", ReceiptLineType.MONEY,
                listOf("macrodroid-revanced" to "MORPHE"),
                "AUTOMATIZACIÓN PRO", "Parche Morphe", "macrodroid",
            )
        }
        if ("solid_explorer" in quiz.selectedApps) {
            addMultiSwap(
                "solid_explorer", "SOLID EXPLORER PRO", ReceiptLineType.MONEY,
                listOf("soild-explorer-revanced" to "MORPHE", "material-files" to "CÓDIGO ABIERTO", "amaze-file-manager" to "CÓDIGO ABIERTO", "fossify-file-manager" to "CÓDIGO ABIERTO"),
                "DESBLOQUEO TOTAL · ARCHIVOS SIN ANUNCIOS", "Elige Morphe o código abierto", "solid_explorer",
            )
        }
        if ("fx_explorer" in quiz.selectedApps) {
            addMultiSwap(
                "fx_explorer", "FX FILE EXPLORER+", ReceiptLineType.MONEY,
                listOf("fx-file-explorer-indrastorms" to "MORPHE", "material-files" to "CÓDIGO ABIERTO", "amaze-file-manager" to "CÓDIGO ABIERTO", "fossify-file-manager" to "CÓDIGO ABIERTO"),
                "CLAVE PLUS · ARCHIVOS SIN ANUNCIOS", "Elige Morphe o código abierto", "fx_explorer",
            )
        }
        if ("file_manager" in quiz.selectedApps) {
            addMultiSwap(
                "file_manager", "ARCHIVOS / COMPRIMIDOS", ReceiptLineType.PRIVACY,
                listOf("rar-revanced" to "MORPHE", "material-files" to "CÓDIGO ABIERTO", "amaze-file-manager" to "CÓDIGO ABIERTO", "fossify-file-manager" to "CÓDIGO ABIERTO"),
                "ARCHIVOS Y COMPRIMIDOS SIN ANUNCIOS", "Elige Morphe o código abierto",
            )
        }

        // 2. Browsers, Social Privacy (Piko/Morphe) & Google Lock-In
        when (quiz.browser) {
            "chrome" -> addMultiSwap(
                "chrome", "CHROME", ReceiptLineType.PRIVACY,
                listOf("brave" to "RECOMENDADA", "cromite" to "CÓDIGO ABIERTO", "ironfox" to "CÓDIGO ABIERTO"),
                "SIN RASTREO PUBLICITARIO", "Elige navegador",
            )
            "samsung" -> addMultiSwap(
                "samsung", "SAMSUNG BROWSER", ReceiptLineType.PRIVACY,
                listOf("cromite" to "RECOMENDADA", "brave" to "RECOMENDADA", "ironfox" to "CÓDIGO ABIERTO"),
                "BLOQUEO DE ANUNCIOS + ANTI-HUELLA", "Elige navegador",
            )
            "edge" -> addMultiSwap(
                "edge", "EDGE", ReceiptLineType.PRIVACY,
                listOf("brave" to "RECOMENDADA", "cromite" to "CÓDIGO ABIERTO", "ironfox" to "CÓDIGO ABIERTO"),
                "SIN BARRAS DE TELEMETRÍA", "Elige navegador",
            )
        }
        if ("instagram" in quiz.selectedApps) {
            addMultiSwap(
                "instagram", "INSTAGRAM", ReceiptLineType.PRIVACY,
                listOf("instagram-piko" to "MORPHE", "rethink-app" to "CORTAFUEGOS"),
                "FEED SIN ANUNCIOS · RASTREADORES BLOQUEADOS", "Elige Morphe o cortafuegos",
            )
        }
        if ("facebook" in quiz.selectedApps) {
            addMultiSwap(
                "facebook", "FACEBOOK", ReceiptLineType.PRIVACY,
                listOf("facebook-revanced" to "MORPHE", "nobook" to "CÓDIGO ABIERTO"),
                "SIN ANUNCIOS · SIN RASTREADORES", "Elige Morphe o código abierto",
            )
        }
        if ("reddit" in quiz.selectedApps) {
            addMultiSwap(
                "reddit", "REDDIT", ReceiptLineType.PRIVACY,
                listOf("reddit-revanced" to "MORPHE", "ml.docilealligator.infinityforreddit" to "CÓDIGO ABIERTO"),
                "FEED SIN ANUNCIOS · SIN AVISOS", "Elige Morphe o código abierto",
            )
        }
        if ("pinterest" in quiz.selectedApps) {
            addMultiSwap(
                "pinterest", "PINTEREST", ReceiptLineType.PRIVACY,
                listOf("pinterest-morphe" to "MORPHE", "rethink-app" to "CORTAFUEGOS"),
                "SIN PINES PATROCINADOS", "Elige Morphe o cortafuegos",
            )
        }
        if ("twitter" in quiz.selectedApps) {
            addMultiSwap(
                "twitter", "X / TWITTER", ReceiptLineType.PRIVACY,
                listOf("twitter-revanced" to "PIKO", "bluesky" to "CÓDIGO ABIERTO", "pachli" to "CÓDIGO ABIERTO", "mastodon" to "CÓDIGO ABIERTO"),
                "PIKO SIN ANUNCIOS · FEEDS ABIERTOS", "Elige Piko o código abierto",
            )
        }
        if ("tiktok" in quiz.selectedApps) {
            addMultiSwap(
                "tiktok", "TIKTOK", ReceiptLineType.PRIVACY,
                listOf("tiktok-revanced" to "MORPHE", "rethink-app" to "CORTAFUEGOS"),
                "SIN ANUNCIOS NI MARCAS DE AGUA", "Elige Morphe o cortafuegos",
            )
        }
        if ("discord" in quiz.selectedApps) {
            addMultiSwap(
                "discord", "DISCORD", ReceiptLineType.PRIVACY,
                listOf("discord-revanced" to "MORPHE", "rethink-app" to "CORTAFUEGOS"),
                "PARCHES MORPHE · MÁS LIMPIO", "Elige Morphe o cortafuegos",
            )
        }
        if ("whatsapp" in quiz.selectedApps) {
            addMultiSwap(
                "whatsapp", "WHATSAPP", ReceiptLineType.PRIVACY,
                listOf("signal-android" to "CÓDIGO ABIERTO", "telegram-revanced" to "MORPHE", "io.element.android.x" to "CÓDIGO ABIERTO"),
                "MENSAJERÍA PRIVADA E2E", "Elige código abierto o Morphe",
            )
        }
        if ("google_photos" in quiz.selectedApps) {
            addMultiSwap(
                "google_photos", "GOOGLE PHOTOS", ReceiptLineType.PRIVACY,
                listOf("google-photos-revanced" to "MORPHE", "io.ente.photos.independent" to "CÓDIGO ABIERTO", "app.alextran.immich" to "CÓDIGO ABIERTO"),
                "COPIA E2E O ILIMITADA", "Elige Morphe o código abierto",
            )
        }
        if ("gmail" in quiz.selectedApps) {
            addMultiSwap(
                "gmail", "GMAIL", ReceiptLineType.PRIVACY,
                listOf("proton-mail-revanced" to "MORPHE", "tutanota" to "CÓDIGO ABIERTO", "thunderbird-android" to "CÓDIGO ABIERTO", "fairemail" to "CÓDIGO ABIERTO"),
                "CIFRADO · SIN RASTREO PUBLICITARIO", "Elige Morphe o código abierto",
            )
        }
        if ("google_drive" in quiz.selectedApps) {
            addMultiSwap(
                "google_drive", "GOOGLE DRIVE & DOCS", ReceiptLineType.PRIVACY,
                listOf("nextcloud" to "CÓDIGO ABIERTO", "libreon" to "CÓDIGO ABIERTO", "cryptomator" to "CÓDIGO ABIERTO"),
                "NUBE PRIVADA Y DOCUMENTOS LOCALES", "Código abierto",
            )
        }
        if ("google_maps" in quiz.selectedApps) {
            addMultiSwap(
                "google_maps", "GOOGLE MAPS", ReceiptLineType.PRIVACY,
                listOf("organic-maps" to "CÓDIGO ABIERTO", "mapy-revanced" to "MORPHE"),
                "SIN CONEXIÓN · CERO RASTREO", "Elige código abierto o Morphe",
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
        val diag = if (pool.isNotEmpty()) pool[abs(seed.hashCode()) % pool.size] else "Es momento de recuperar tu teléfono."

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
        planApps: List<ForkixAppItem>,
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
                "MEJORA DE PRIVACIDAD"
            } else {
                "SIN ANUNCIOS"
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
                fromLabel = app.replacesLabel.ifBlank { "APP ANTERIOR" }.uppercase(Locale.ROOT),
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
        val diag = if (pool.isNotEmpty()) pool[abs(seed.hashCode()) % pool.size] else "Tu plan de mejora actual."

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

    private fun inferSavingsKey(app: ForkixAppItem): String? {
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

    fun encodeShareUri(apps: List<ForkixAppItem>): String {
        val codes = apps.map { it.shortCode.ifBlank { it.id } }
        return "forkix://plan/v1=${codes.joinToString(".")}"
    }

    fun decodeShareUri(uriString: String, allApps: List<ForkixAppItem>): List<ForkixAppItem> {
        val raw = uriString.substringAfter("v1=", "")
        if (raw.isBlank()) return emptyList()
        val byCode = allApps.filter { it.shortCode.isNotBlank() }.associateBy { it.shortCode }
        val byId = allApps.associateBy { it.id }
        return raw.split(".").mapNotNull { token -> byCode[token] ?: byId[token] }
    }
}
