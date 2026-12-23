package com.forkix.app.data.model

import androidx.compose.runtime.Immutable
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

@Immutable
data class CurrencyInfo(
    val code: String,
    val name: String,
    val symbol: String,
    val country: String,
    val fractionDigits: Int,
    val usdRate: Double,
)

object CurrencyCatalog {
    val ALL: List<CurrencyInfo> = listOf(
        CurrencyInfo("USD", "US Dollar", "$", "United States", 2, 1.0),
        CurrencyInfo("INR", "Indian Rupee", "₹", "India", 0, 84.5),
        CurrencyInfo("EUR", "Euro", "€", "Eurozone", 2, 0.92),
        CurrencyInfo("GBP", "British Pound", "£", "United Kingdom", 2, 0.79),
        CurrencyInfo("CAD", "Canadian Dollar", "CA$", "Canada", 2, 1.40),
        CurrencyInfo("AUD", "Australian Dollar", "A$", "Australia", 2, 1.53),
        CurrencyInfo("JPY", "Japanese Yen", "¥", "Japan", 0, 154.0),
        CurrencyInfo("KRW", "South Korean Won", "₩", "South Korea", 0, 1395.0),
        CurrencyInfo("CNY", "Chinese Yuan", "¥", "China", 2, 7.24),
        CurrencyInfo("AED", "UAE Dirham", "AED ", "United Arab Emirates", 2, 3.6725),
        CurrencyInfo("SAR", "Saudi Riyal", "SAR ", "Saudi Arabia", 2, 3.75),
        CurrencyInfo("KWD", "Kuwaiti Dinar", "KWD ", "Kuwait", 3, 0.308),
        CurrencyInfo("BHD", "Bahraini Dinar", "BHD ", "Bahrain", 3, 0.376),
        CurrencyInfo("QAR", "Qatari Riyal", "QAR ", "Qatar", 2, 3.64),
        CurrencyInfo("OMR", "Omani Rial", "OMR ", "Oman", 3, 0.385),
        CurrencyInfo("IQD", "Iraqi Dinar", "IQD ", "Iraq", 0, 1310.0),
        CurrencyInfo("EGP", "Egyptian Pound", "EGP ", "Egypt", 2, 49.5),
        CurrencyInfo("TRY", "Turkish Lira", "₺", "Turkey", 2, 34.8),
        CurrencyInfo("BRL", "Brazilian Real", "R$", "Brazil", 2, 5.85),
        CurrencyInfo("MXN", "Mexican Peso", "MX$", "Mexico", 2, 20.3),
        CurrencyInfo("SGD", "Singapore Dollar", "S$", "Singapore", 2, 1.34),
        CurrencyInfo("MYR", "Malaysian Ringgit", "RM", "Malaysia", 2, 4.46),
        CurrencyInfo("IDR", "Indonesian Rupiah", "Rp", "Indonesia", 0, 15850.0),
        CurrencyInfo("PHP", "Philippine Peso", "₱", "Philippines", 2, 58.6),
        CurrencyInfo("THB", "Thai Baht", "฿", "Thailand", 2, 34.4),
        CurrencyInfo("VND", "Vietnamese Dong", "₫", "Vietnam", 0, 25400.0),
        CurrencyInfo("PKR", "Pakistani Rupee", "Rs ", "Pakistan", 0, 278.0),
        CurrencyInfo("BDT", "Bangladeshi Taka", "৳", "Bangladesh", 0, 119.5),
        CurrencyInfo("LKR", "Sri Lankan Rupee", "Rs ", "Sri Lanka", 0, 292.0),
        CurrencyInfo("NPR", "Nepalese Rupee", "Rs ", "Nepal", 0, 135.2),
        CurrencyInfo("PLN", "Polish Zloty", "zł", "Poland", 2, 4.08),
        CurrencyInfo("CHF", "Swiss Franc", "CHF ", "Switzerland", 2, 0.88),
        CurrencyInfo("SEK", "Swedish Krona", "kr", "Sweden", 2, 10.95),
        CurrencyInfo("NOK", "Norwegian Krone", "kr", "Norway", 2, 11.15),
        CurrencyInfo("DKK", "Danish Krone", "kr", "Denmark", 2, 6.87),
        CurrencyInfo("CZK", "Czech Koruna", "Kč", "Czechia", 2, 23.4),
        CurrencyInfo("HUF", "Hungarian Forint", "Ft", "Hungary", 0, 378.0),
        CurrencyInfo("RON", "Romanian Leu", "RON ", "Romania", 2, 4.58),
        CurrencyInfo("UAH", "Ukrainian Hryvnia", "₴", "Ukraine", 2, 41.5),
        CurrencyInfo("RUB", "Russian Ruble", "₽", "Russia", 2, 99.0),
        CurrencyInfo("ZAR", "South African Rand", "R", "South Africa", 2, 18.1),
        CurrencyInfo("NGN", "Nigerian Naira", "₦", "Nigeria", 0, 1620.0),
        CurrencyInfo("KES", "Kenyan Shilling", "KSh ", "Kenya", 2, 129.0),
        CurrencyInfo("ARS", "Argentine Peso", "AR$", "Argentina", 0, 998.0),
        CurrencyInfo("CLP", "Chilean Peso", "CLP$", "Chile", 0, 975.0),
        CurrencyInfo("COP", "Colombian Peso", "COP$", "Colombia", 0, 4390.0),
        CurrencyInfo("NZD", "New Zealand Dollar", "NZ$", "New Zealand", 2, 1.69),
        CurrencyInfo("HKD", "Hong Kong Dollar", "HK$", "Hong Kong", 2, 7.78),
        CurrencyInfo("TWD", "New Taiwan Dollar", "NT$", "Taiwan", 0, 32.5),
        CurrencyInfo("ILS", "Israeli Shekel", "₪", "Israel", 2, 3.74),
    )

    private val byCode: Map<String, CurrencyInfo> = ALL.associateBy { it.code }

    fun find(code: String): CurrencyInfo = byCode[code.uppercase(Locale.ROOT)] ?: ALL.first()

    fun convertFromUsd(usdAmount: Double, targetCode: String): Double {
        val info = find(targetCode)
        return usdAmount * info.usdRate
    }

    fun convertToUsd(amount: Double, sourceCode: String): Double {
        val info = find(sourceCode)
        return if (info.code == "USD") amount else amount / info.usdRate.coerceAtLeast(0.0001)
    }

    fun orderedForSelection(selectedCode: String): List<CurrencyInfo> {
        val selected = find(selectedCode)
        val usd = find("USD")
        val priority = listOf(selected, usd).distinctBy { it.code }
        val priorityCodes = priority.mapTo(HashSet()) { it.code }
        return priority + ALL.filter { it.code !in priorityCodes }
    }

    fun defaultForLocale(locale: Locale = Locale.getDefault()): String {
        val country = locale.country.uppercase(Locale.ROOT)
        return when (country) {
            "IN" -> "INR"
            "GB", "UK" -> "GBP"
            "CA" -> "CAD"
            "AU" -> "AUD"
            "JP" -> "JPY"
            "KR" -> "KRW"
            "CN" -> "CNY"
            "AE" -> "AED"
            "SA" -> "SAR"
            "KW" -> "KWD"
            "BR" -> "BRL"
            "MX" -> "MXN"
            "TR" -> "TRY"
            "ID" -> "IDR"
            "PH" -> "PHP"
            "VN" -> "VND"
            "TH" -> "THB"
            "PK" -> "PKR"
            "BD" -> "BDT"
            "SG" -> "SGD"
            "MY" -> "MYR"
            "PL" -> "PLN"
            "CH" -> "CHF"
            "RU" -> "RUB"
            "UA" -> "UAH"
            "NG" -> "NGN"
            "ZA" -> "ZAR"
            "DE", "FR", "IT", "ES", "NL", "BE", "AT", "PT", "IE", "FI", "GR" -> "EUR"
            else -> "USD"
        }
    }

    fun format(amount: Double, currencyCode: String): String {
        val info = find(currencyCode)
        if (info.code == "INR") {
            val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"))
            return "₹" + nf.format(amount.roundToLong())
        }
        return if (info.fractionDigits == 0) {
            val nf = NumberFormat.getNumberInstance(Locale.US)
            "${info.symbol}${nf.format(amount.roundToLong())}"
        } else {
            val factor = Math.pow(10.0, info.fractionDigits.toDouble())
            val rounded = (amount * factor).roundToLong() / factor
            val str = if (rounded % 1.0 == 0.0) {
                NumberFormat.getNumberInstance(Locale.US).format(rounded.toLong())
            } else {
                String.format(Locale.US, "%.${info.fractionDigits}f", rounded)
            }
            "${info.symbol}$str"
        }
    }
}

@Immutable
data class LanguageOption(
    val tag: String,
    val nativeName: String,
    val englishName: String,
)

@Immutable
data class ForkixStrings(
    val tabStore: String = "Tienda",
    val tabMorphe: String = "Parcheadas",
    val tabUpgrade: String = "Mejorar",
    val tabPlan: String = "Plan",
    val tabRadar: String = "Radar",
    val tabUpdates: String = "Actualizaciones",
    val tabSettings: String = "Ajustes",
    val colorModeLabel: String = "Apariencia",
    val colorModeLight: String = "Modo claro",
    val colorModeDark: String = "Modo oscuro",
    val colorModeSystem: String = "Seguir sistema",
    val dynamicColorLabel: String = "Color dinámico (Material You)",
    val btnGet: String = "Instalar",
    val btnOpen: String = "Abrir",
    val btnUpdate: String = "Actualizar",
    val btnDone: String = "Listo",
    val btnBuilding: String = "Compilando",
    val searchPlaceholder: String = "Buscar en FORKIX…",
    val featuredTitle: String = "Destacadas",
    val directoryTitle: String = "Catálogo FORKIX",
    val allFilter: String = "Todo",
    val scanTitle: String = "Escanear teléfono",
    val yourPlanTitle: String = "Tu plan",
    val executePlan: String = "Ejecutar plan",
    val printReceipt: String = "Ver recibo de ahorro",
    val updatesTab: String = "Actualizaciones",
    val savedTab: String = "Guardados",
    val toolsTab: String = "Herramientas",
    val checkNow: String = "Buscar ahora",
    val updateAll: String = "Actualizar todo",
    val stopUpdates: String = "Detener actualizaciones",
    val storeUpdateBadge: String = "ACTUALIZACIÓN DE FORKIX",
    val welcomeTitle: String = "Bienvenido a FORKIX",
    val welcomeSubtitle: String = "Elige el idioma y la moneda para estimar el ahorro.",
    val languageLabel: String = "Idioma",
    val currencyLabel: String = "Moneda",
    val continueLabel: String = "Continuar",
    val settingsTitle: String = "Ajustes",
    val systemDefaultLabel: String = "Predeterminado del sistema",
    val appearanceLocaleSection: String = "Apariencia e idioma",
    val uiSounds: String = "Sonidos de la interfaz",
    val volumeLabel: String = "Volumen",
    val listScrollTicks: String = "Sonido al desplazar listas",
    val respectSilentDnd: String = "Respetar silencio / No molestar",
    val reduceMotion: String = "Reducir movimiento",
    val installerSafetySection: String = "Instalación y seguridad",
    val shizukuAutoInstall: String = "Instalación automática con Shizuku",
    val includeUnofficialSavings: String = "Incluir apps no oficiales en el ahorro",
    val virusTotalApiKey: String = "Clave API de VirusTotal",
    val virusTotalHint: String = "Clave personal opcional para ampliar el cupo de análisis.",
    val pasteVtKeyHint: String = "Pega la clave API de VirusTotal",
    val configuredLabel: String = "Configurada",
    val builtInLabel: String = "Integrada",
    val savedLabel: String = "Guardada",
    val notSetLabel: String = "Sin configurar",
    val clearDownloadedApks: String = "Borrar APK descargados",
    val cleanLabel: String = "Limpio",
    val storeSection: String = "FORKIX",
    val sendFeedback: String = "Enviar comentarios",
    val quickGuideLabel: String = "Guía rápida",
    val storeVersionLabel: String = "Versión de FORKIX",
    val searchCurrenciesHint: String = "Buscar monedas…",
    val backLabel: String = "Atrás",
    val saveLabel: String = "Guardar",
    val cancelLabel: String = "Cancelar",
    val addLabel: String = "Añadir",
    val removeLabel: String = "Quitar",
    val statusActive: String = "Activo",
    val statusReady: String = "Listo",
    val statusOff: String = "Apagado",
    val refreshCatalogIndex: String = "Actualizar índice del catálogo",
    val syncingLabel: String = "Sincronizando…",
    val simulatePhoneAudit: String = "Simular análisis del teléfono",
    val exportBackupJson: String = "Exportar copia JSON",
    val externalFeedsSection: String = "Fuentes externas",
    val mountJsonFeed: String = "Añadir repositorio JSON",
    val availableUpdatesTitle: String = "Actualizaciones disponibles",
    val allUpToDateTitle: String = "Todas las apps están al día",
    val allUpToDateSubtitle: String = "Ninguna app del catálogo tiene actualizaciones pendientes.",
    val pendingBuildsTitle: String = "Compilaciones pendientes",
    val upToDateTitle: String = "Al día",
    val noSavedAppsTitle: String = "No hay apps guardadas",
    val noSavedAppsSubtitle: String = "Guarda apps mientras exploras para verlas aquí.",
    val openSourceFilter: String = "Código abierto",
    val morpheFilter: String = "Parcheadas",
    val popularUpgradesTitle: String = "Mejoras populares",
    val openSourceEssentialsTitle: String = "Esenciales de código abierto",
    val patchedBuildsTitle: String = "Apps parcheadas",
    val curatedBundlesTitle: String = "Paquetes recomendados",
    val pickedForYouTitle: String = "Recomendadas para tu teléfono",
    val resultsLabel: String = "Resultados",
    val sortLabel: String = "Ordenar",
    val sortRecommended: String = "Recomendadas",
    val sortAZ: String = "A–Z",
    val sortZA: String = "Z–A",
    val sortVerifiedFirst: String = "Verificadas primero",
    val sortInstalledFirst: String = "Instaladas primero",
    val scanPromptTitle: String = "¿Escanear tu teléfono?",
    val scanPromptBody: String = "Escanea las apps instaladas para detectar suscripciones de pago y rastreadores que puedes reemplazar gratis, y luego genera tu recibo de ahorro.",
    val scanNowLabel: String = "Escanear ahora",
    val laterLabel: String = "Más tarde",
    val tutorialBadge: String = "GUÍA RÁPIDA",
    val tutorialSkip: String = "Saltar",
    val tutorialNext: String = "Siguiente",
    val tutorialDone: String = "Empezar",
    val tutorialStep1Title: String = "1. Tienda — Buscar y explorar",
    val tutorialStep1Body: String = "Explora apps de código abierto y parcheadas, ordena listas o busca por palabras clave.",
    val tutorialStepMorpheTitle: String = "Apps parcheadas",
    val tutorialStepMorpheBody: String = "Encuentra versiones Morphe y Piko sin anuncios, con espejos de respaldo automáticos.",
    val tutorialStep2Title: String = "2. Mejorar — Escanear y ahorrar",
    val tutorialStep2Body: String = "Escanea las apps instaladas para encontrar reemplazos gratuitos y ver tu recibo de ahorro anual.",
    val tutorialStepPlanTitle: String = "3. Plan — Cola de reemplazos",
    val tutorialStepPlanBody: String = "Guarda los reemplazos, revisa el recibo de ahorro o pulsa Ejecutar plan para instalarlos en orden.",
    val tutorialStep4Title: String = "4. Radar — Seguir cualquier repositorio",
    val tutorialStep4Body: String = "Pega la URL de un repositorio de GitHub, GitLab o Codeberg para seguir e instalar sus versiones.",
    val tutorialStep3Title: String = "5. Ajustes — Actualizaciones y herramientas",
    val tutorialStep3Body: String = "Revisa actualizaciones, gestiona apps guardadas y activa la instalación silenciosa con Shizuku.",
    val btnRetry: String = "Reintentar",
    val btnUninstall: String = "Desinstalar",
    val btnAppInfo: String = "Info de la app",
    val installedBadge: String = "Instalada",
    val detailPackageCol: String = "PAQUETE",
    val detailSourceCol: String = "ORIGEN",
    val detailCategoryCol: String = "CATEGORÍA",
    val detailWhySwitch: String = "Por qué cambiar",
    val detailPreview: String = "Vista previa",
    val detailInformation: String = "Información",
    val addToPlan: String = "Añadir al plan",
    val inPlanLabel: String = "En el plan",
    val apkInfoLabel: String = "Info del APK",
    val sourceLinkLabel: String = "Código fuente",
    val planSwappedLabel: String = "Reemplazadas",
    val planEmptyTitle: String = "Tu plan de reemplazo está vacío",
    val planEmptyBody: String = "Escanea el teléfono o añade alternativas desde cualquier ficha para seguir reemplazos y ahorro.",
    val pendingSwapsTitle: String = "Reemplazos pendientes",
    val radarTrackedSuffix: String = "fuentes en seguimiento",
    val radarFilterHint: String = "Filtrar repositorios…",
    val radarTrackPreReleases: String = "Seguir versiones preliminares",
    val radarSwitchToStable: String = "Cambiar a estable",
    val morpheSearchHint: String = "Buscar apps parcheadas",
    val morpheCompanionHeading: String = "Necesarias para apps parcheadas",
    val morpheReleasesTitle: String = "Versiones",
    val morpheMatchingTitle: String = "Resultados",
    val morpheInstalledOnly: String = "Solo instaladas",
    val feedbackHint: String = "Escribe una sugerencia…",
    val feedbackSend: String = "Enviar",
    val feedbackSending: String = "Enviando…",
    val feedbackSkip: String = "Saltar",
    val themeLabel: String = "Tema",
    val themeLiquidGlass: String = "Cristal líquido",
    val themeLiquidGlassDesc: String = "Desenfoque translúcido opcional",
    val themeNormal: String = "Normal",
    val themeNormalDesc: String = "Superficies sólidas, fluido en cualquier teléfono",
    val themeMaterial: String = "Material 3",
    val themeMaterialDesc: String = "Material 3 nativo, claro y oscuro",
    val abiPreferenceLabel: String = "Arquitectura del instalador (ABI)",
    val abiRecommendedBadge: String = "Ideal para tu teléfono",
    val btnInstallCached: String = "Instalar",
    val installReadyTitle: String = "Listo para instalar",
    val reinstallCleanAction: String = "Desinstalar y reinstalar",
    val openInstallerAction: String = "Instalador del sistema",
)

object LanguageCatalog {
    val SUPPORTED: List<LanguageOption> = listOf(
        LanguageOption("", "Predeterminado del sistema", "Auto"),
        LanguageOption("en", "English", "English"),
        LanguageOption("hi", "हिन्दी", "Hindi"),
        LanguageOption("ar", "العربية", "Arabic"),
        LanguageOption("es", "Español", "Spanish"),
        LanguageOption("fr", "Français", "French"),
        LanguageOption("de", "Deutsch", "German"),
        LanguageOption("pt", "Português", "Portuguese"),
        LanguageOption("ru", "Русский", "Russian"),
        LanguageOption("tr", "Türkçe", "Turkish"),
        LanguageOption("it", "Italiano", "Italian"),
        LanguageOption("ja", "日本語", "Japanese"),
        LanguageOption("ko", "한국어", "Korean"),
        LanguageOption("zh-CN", "中文 (简体)", "Chinese Simplified"),
        LanguageOption("id", "Bahasa Indonesia", "Indonesian"),
        LanguageOption("vi", "Tiếng Việt", "Vietnamese"),
        LanguageOption("pl", "Polski", "Polish"),
        LanguageOption("nl", "Nederlands", "Dutch"),
        LanguageOption("uk", "Українська", "Ukrainian"),
        LanguageOption("bn", "বাংলা", "Bengali"),
        LanguageOption("ta", "தமிழ்", "Tamil"),
        LanguageOption("te", "తెలుగు", "Telugu"),
    )

    val RTL_CODES = setOf("ar", "he", "iw", "fa", "ur")

    fun resolveTag(tag: String): String {
        if (tag.isNotBlank()) return tag
        val sys = Locale.getDefault()
        val lang = sys.language.lowercase(Locale.ROOT)
        return when {
            lang == "zh" -> "zh-CN"
            SUPPORTED.any { it.tag.equals(lang, true) || it.tag.substringBefore('-').equals(lang, true) } -> lang
            else -> "es"
        }
    }

    fun isRtl(tag: String): Boolean {
        val eff = resolveTag(tag).substringBefore('-').lowercase(Locale.ROOT)
        return eff in RTL_CODES
    }

    fun displayName(tag: String, systemDefaultText: String = "Predeterminado del sistema"): String =
        if (tag.isBlank()) systemDefaultText
        else SUPPORTED.firstOrNull { it.tag.equals(tag, true) }?.nativeName ?: systemDefaultText

    fun stringsFor(tag: String): ForkixStrings {
        val code = resolveTag(tag).lowercase(Locale.ROOT)
        return when {
            code.startsWith("en") -> ForkixStrings(
                tabStore = "Store", tabMorphe = "Patched", tabUpgrade = "Upgrade", tabPlan = "Plan", tabRadar = "Radar",
                tabUpdates = "Updates", tabSettings = "Settings",
                colorModeLabel = "Appearance", colorModeLight = "Light mode", colorModeDark = "Dark mode",
                colorModeSystem = "Follow system", dynamicColorLabel = "Dynamic color (Material You)",
                btnGet = "Install", btnOpen = "Open", btnUpdate = "Update", btnDone = "Done", btnBuilding = "Building",
                searchPlaceholder = "Search FORKIX…", featuredTitle = "Featured", directoryTitle = "FORKIX Catalog", allFilter = "All",
                scanTitle = "Scan phone", yourPlanTitle = "Your plan", executePlan = "Run plan", printReceipt = "View savings receipt",
                updatesTab = "Updates", savedTab = "Saved", toolsTab = "Tools", checkNow = "Check now", updateAll = "Update all",
                stopUpdates = "Stop updates", storeUpdateBadge = "FORKIX UPDATE",
                welcomeTitle = "Welcome to FORKIX", welcomeSubtitle = "Choose your language and currency for savings estimates.",
                languageLabel = "Language", currencyLabel = "Currency", continueLabel = "Continue",
                settingsTitle = "Settings", systemDefaultLabel = "System default", appearanceLocaleSection = "Appearance & language",
                uiSounds = "Interface sounds", volumeLabel = "Volume", listScrollTicks = "List scroll sounds",
                respectSilentDnd = "Respect silent / Do Not Disturb", reduceMotion = "Reduce motion",
                installerSafetySection = "Installer & safety", shizukuAutoInstall = "Shizuku auto-install",
                includeUnofficialSavings = "Include unofficial apps in savings", virusTotalApiKey = "VirusTotal API key",
                virusTotalHint = "Optional personal key for a higher scan quota.", pasteVtKeyHint = "Paste VirusTotal API key",
                configuredLabel = "Configured", builtInLabel = "Built-in", savedLabel = "Saved", notSetLabel = "Not set",
                clearDownloadedApks = "Clear downloaded APKs", cleanLabel = "Clean", storeSection = "FORKIX",
                sendFeedback = "Send feedback", quickGuideLabel = "Quick guide", storeVersionLabel = "FORKIX version",
                searchCurrenciesHint = "Search currencies…", backLabel = "Back", saveLabel = "Save", cancelLabel = "Cancelar",
                addLabel = "Añadir", removeLabel = "Quitar", statusActive = "Active", statusReady = "Ready", statusOff = "Off",
                refreshCatalogIndex = "Actualizar catalog index", syncingLabel = "Syncing…",
                simulatePhoneAudit = "Simulate phone audit", exportBackupJson = "Export JSON backup",
                externalFeedsSection = "External feeds", mountJsonFeed = "Add JSON repository",
                availableUpdatesTitle = "Available updates", allUpToDateTitle = "All apps are up to date",
                allUpToDateSubtitle = "No catalog apps have pending updates.",
                pendingBuildsTitle = "Pending builds", upToDateTitle = "Up to date",
                noSavedAppsTitle = "No saved apps", noSavedAppsSubtitle = "Save apps while browsing to find them here.",
                openSourceFilter = "Open source", morpheFilter = "Patched",
                popularUpgradesTitle = "Popular upgrades", openSourceEssentialsTitle = "Open-source essentials",
                patchedBuildsTitle = "Patched apps", curatedBundlesTitle = "Starter packs",
                pickedForYouTitle = "Recommended for your phone", resultsLabel = "Results", sortLabel = "Sort",
                sortRecommended = "Recommended", sortAZ = "A–Z", sortZA = "Z–A",
                sortVerifiedFirst = "Verified first", sortInstalledFirst = "Installed first",
                scanPromptTitle = "Scan your phone?", scanPromptBody = "Scan installed apps to find paid subscriptions and trackers you can replace for free.",
                scanNowLabel = "Scan now", laterLabel = "Más tarde",
                tutorialBadge = "QUICK START", tutorialSkip = "Skip", tutorialNext = "Next", tutorialDone = "Get started",
                tutorialStep1Title = "1. Store — Search & browse", tutorialStep1Body = "Browse open-source and patched apps, sort lists, or search by keyword.",
                tutorialStepMorpheTitle = "Patched apps", tutorialStepMorpheBody = "Find ad-free Morphe and Piko builds with backup mirrors.",
                tutorialStep2Title = "2. Upgrade — Scan & save", tutorialStep2Body = "Scan installed apps to find free replacements and preview yearly savings.",
                tutorialStepPlanTitle = "3. Plan — Replacement queue", tutorialStepPlanBody = "Keep swaps in your checklist, view the savings receipt, or run the plan.",
                tutorialStep4Title = "4. Radar — Track any repo", tutorialStep4Body = "Paste a GitHub, GitLab, or Codeberg URL to track direct releases.",
                tutorialStep3Title = "5. Settings — Updates & tools", tutorialStep3Body = "Check updates, manage saved apps, and enable Shizuku silent install.",
                btnRetry = "Retry", btnUninstall = "Uninstall", btnAppInfo = "App info", installedBadge = "Installed",
                detailPackageCol = "PACKAGE", detailSourceCol = "SOURCE", detailCategoryCol = "CATEGORY",
                detailWhySwitch = "Why switch", detailPreview = "Preview", detailInformation = "Information",
                addToPlan = "Add to plan", inPlanLabel = "In plan", apkInfoLabel = "APK info", sourceLinkLabel = "Source",
                planSwappedLabel = "Replaced", planEmptyTitle = "Your replacement plan is empty",
                planEmptyBody = "Scan your phone or add alternatives from any app page.",
                pendingSwapsTitle = "Pending replacements", radarTrackedSuffix = "sources tracked",
                radarFilterHint = "Filter tracked repos…", radarTrackPreReleases = "Track pre-releases",
                radarSwitchToStable = "Switch to stable", morpheSearchHint = "Search patched apps",
                morpheCompanionHeading = "Required for patched apps", morpheReleasesTitle = "Releases",
                morpheMatchingTitle = "Matching builds", morpheInstalledOnly = "Installed only",
                feedbackHint = "Share a suggestion…", feedbackSend = "Send", feedbackSending = "Sending…", feedbackSkip = "Skip",
                themeLabel = "Theme", themeLiquidGlass = "Liquid glass", themeLiquidGlassDesc = "Optional translucent blur",
                themeNormal = "Normal", themeNormalDesc = "Solid surfaces, smooth on any phone",
                themeMaterial = "Material 3", themeMaterialDesc = "Native Material 3, light and dark",
                abiPreferenceLabel = "Installer architecture (ABI)", abiRecommendedBadge = "Best for your phone",
                btnInstallCached = "Install", installReadyTitle = "Ready to install",
                reinstallCleanAction = "Uninstall & reinstall", openInstallerAction = "System installer",
            )
            code.startsWith("es") -> ForkixStrings()
            code.startsWith("it") -> ForkixStrings(
                tabStore = "Store", tabMorphe = "Morphe", tabUpgrade = "Sostituisci", tabPlan = "Piano", tabRadar = "Radar", tabUpdates = "Aggiorna",
                btnGet = "OTTIENI", btnOpen = "APRI", btnUpdate = "AGGIORNA", btnDone = "FATTO", btnBuilding = "IN CREAZIONE",
                searchPlaceholder = "Cerca app o parole chiave", featuredTitle = "In evidenza", directoryTitle = "Catalogo", allFilter = "Tutte",
                scanTitle = "Scansiona telefono", yourPlanTitle = "Il tuo piano", executePlan = "Avvia piano", printReceipt = "Vedi ricevuta",
                updatesTab = "Aggiorna", savedTab = "Salvate", toolsTab = "Strumenti", checkNow = "Controlla ora", updateAll = "Aggiorna tutto",
                stopUpdates = "Ferma aggiorn.", storeUpdateBadge = "AGGIORNAMENTO STORE",
                welcomeTitle = "Benvenuto su FORKIX", welcomeSubtitle = "Scegli la lingua e la valuta per stimare i risparmi.",
                languageLabel = "Lingua", currencyLabel = "Valuta", continueLabel = "Continua",
                settingsTitle = "Impostazioni", systemDefaultLabel = "Predefinito di sistema",
                appearanceLocaleSection = "Aspetto e lingua", uiSounds = "Suoni interfaccia", volumeLabel = "Volume",
                listScrollTicks = "Suono scorrimento", respectSilentDnd = "Rispetta silenzioso / Non disturbare", reduceMotion = "Riduci animazioni",
                installerSafetySection = "Installazione e sicurezza", shizukuAutoInstall = "Installazione automatica Shizuku",
                includeUnofficialSavings = "Includi build non ufficiali nei risparmi", virusTotalApiKey = "Chiave API VirusTotal",
                virusTotalHint = "Chiave personale opzionale per più scansioni.", pasteVtKeyHint = "Incolla chiave API VirusTotal",
                configuredLabel = "Configurata", builtInLabel = "Integrata", savedLabel = "Salvata", notSetLabel = "Non impostata",
                clearDownloadedApks = "Pulisci APK scaricati", cleanLabel = "Pulito",
                storeSection = "Store", sendFeedback = "Invia feedback", quickGuideLabel = "Guida rapida", storeVersionLabel = "Versione FORKIX",
                searchCurrenciesHint = "Cerca valuta…", backLabel = "Indietro", saveLabel = "Salva", cancelLabel = "Annulla", addLabel = "Aggiungi", removeLabel = "Rimuovi",
                statusActive = "Attivo", statusReady = "Pronto", statusOff = "Spento",
                refreshCatalogIndex = "Aggiorna indice catalogo", syncingLabel = "Sincronizzazione…",
                simulatePhoneAudit = "Simula analisi dispositivo", exportBackupJson = "Esporta backup JSON",
                externalFeedsSection = "Feed esterni", mountJsonFeed = "Aggiungi repository JSON",
                availableUpdatesTitle = "Aggiornamenti disponibili", allUpToDateTitle = "Tutte le app sono aggiornate",
                allUpToDateSubtitle = "Nessuna app monitorata ha aggiornamenti in sospeso.",
                pendingBuildsTitle = "Build in attesa", upToDateTitle = "Aggiornate",
                noSavedAppsTitle = "Nessuna app salvata", noSavedAppsSubtitle = "Salva le app mentre esplori per ritrovarle qui.",
                openSourceFilter = "Open Source", morpheFilter = "Morphe",
                popularUpgradesTitle = "Alternative popolari", openSourceEssentialsTitle = "Essenziali Open Source", patchedBuildsTitle = "Build modificate",
                curatedBundlesTitle = "Raccolte consigliate", pickedForYouTitle = "Consigliate per il tuo dispositivo",
                resultsLabel = "Risultati", sortLabel = "Ordina", sortRecommended = "Consigliati", sortAZ = "A–Z", sortZA = "Z–A",
                sortVerifiedFirst = "Verificate prima", sortInstalledFirst = "Installate prima",
                scanPromptTitle = "Scansionare il telefono?", scanPromptBody = "Analizza le app installate per trovare alternative gratuite senza abbonamenti né tracker.",
                scanNowLabel = "SCANSIONA ORA", laterLabel = "PIÙ TARDI",
                tutorialBadge = "GUIDA RAPIDA", tutorialSkip = "Salta", tutorialNext = "Avanti", tutorialDone = "Inizia",
                tutorialStep1Title = "1. Store — Esplora e cerca", tutorialStep1Body = "Sfoglia app open source e Morphe, ordina gli elenchi o cerca per parole chiave.",
                tutorialStepMorpheTitle = "2. Morphe — Build modificate", tutorialStepMorpheBody = "Trova YouTube, YT Music, Reddit e altre build Morphe senza pubblicità.",
                tutorialStep2Title = "3. Sostituisci — Analisi e risparmio", tutorialStep2Body = "Scansiona le app installate per trovare alternative gratuite e stimare il risparmio.",
                tutorialStepPlanTitle = "4. Piano — Coda rapida", tutorialStepPlanBody = "Raccogli le app da installare e avvia l'installazione in sequenza o stampa la ricevuta.",
                tutorialStep4Title = "5. Radar — Segui qualsiasi repo", tutorialStep4Body = "Incolla un link GitHub, GitLab o Codeberg per seguire le release dirette.",
                tutorialStep3Title = "6. Aggiorna — Coda e strumenti", tutorialStep3Body = "Controlla e aggiorna le app in sequenza o attiva Shizuku nelle impostazioni.",
                btnRetry = "RIPROVA", btnUninstall = "Disinstalla", btnAppInfo = "Info app", installedBadge = "Installata",
                detailPackageCol = "PACCHETTO", detailSourceCol = "FONTE", detailCategoryCol = "CATEGORIA",
                detailWhySwitch = "Perché cambiare", detailPreview = "Anteprima", detailInformation = "Informazioni",
                addToPlan = "Aggiungi al piano", inPlanLabel = "Nel piano", apkInfoLabel = "Info APK", sourceLinkLabel = "Sorgente",
                planSwappedLabel = "Sostituite", planEmptyTitle = "Il tuo piano è vuoto",
                planEmptyBody = "Scansiona il telefono o aggiungi alternative da qualsiasi scheda app.",
                pendingSwapsTitle = "Sostituzioni in sospeso",
                radarTrackedSuffix = "Fonti monitorate", radarFilterHint = "Filtra repo…",
                radarTrackPreReleases = "Segui pre-release", radarSwitchToStable = "Passa a Stabile",
                morpheSearchHint = "Cerca build Morphe", morpheCompanionHeading = "Richiesti per le app modificate",
                morpheReleasesTitle = "Release", morpheMatchingTitle = "Risultati", morpheInstalledOnly = "Solo installate",
                feedbackHint = "Scrivi un suggerimento…", feedbackSend = "Invia", feedbackSending = "Invio…", feedbackSkip = "Salta",
                themeLabel = "Tema", themeLiquidGlass = "Liquid Glass", themeLiquidGlassDesc = "Sfocatura e rifrazione (predefinito)",
                themeNormal = "Normale", themeNormalDesc = "Scuro veloce senza sfocatura",
                themeMaterial = "Material", themeMaterialDesc = "Superfici Material 3 · fluido",
                abiPreferenceLabel = "Architettura APK (ABI)", abiRecommendedBadge = "Consigliato per il telefono",
                btnInstallCached = "INSTALLA", installReadyTitle = "Pronto per l'installazione",
                reinstallCleanAction = "Disinstalla e reinstalla", openInstallerAction = "Programma di installazione",
            )
            code.startsWith("ja") -> ForkixStrings(
                tabStore = "ストア", tabMorphe = "Morphe", tabUpgrade = "入替", tabPlan = "プラン", tabRadar = "レーダー", tabUpdates = "更新",
                btnGet = "入手", btnOpen = "開く", btnUpdate = "更新", btnDone = "完了", btnBuilding = "ビルド中",
                searchPlaceholder = "アプリ名やキーワードで検索", featuredTitle = "おすすめ", directoryTitle = "一覧", allFilter = "すべて",
                scanTitle = "端末をスキャン", yourPlanTitle = "プラン", executePlan = "一括実行", printReceipt = "レシートを見る",
                updatesTab = "更新", savedTab = "保存済み", toolsTab = "ツール", checkNow = "今すぐ確認", updateAll = "すべて更新",
                stopUpdates = "更新を停止", storeUpdateBadge = "ストア更新",
                welcomeTitle = "FORKIX へようこそ", welcomeSubtitle = "表示言語と節約額の通貨を選択してください。",
                languageLabel = "言語", currencyLabel = "通貨", continueLabel = "続ける",
                settingsTitle = "設定", systemDefaultLabel = "システム設定に従う",
                appearanceLocaleSection = "外観と言語・地域", uiSounds = "操作サウンド", volumeLabel = "音量",
                listScrollTicks = "スクロール時のクリック音", respectSilentDnd = "マナー・おやすみモードに合わせる", reduceMotion = "アニメーションを抑える",
                installerSafetySection = "インストールと安全性", shizukuAutoInstall = "Shizuku 自動インストール",
                includeUnofficialSavings = "非公式ビルドも節約額に含める", virusTotalApiKey = "VirusTotal APIキー",
                virusTotalHint = "スキャン上限を増やすための任意の個人キーです。", pasteVtKeyHint = "VirusTotal APIキーを貼り付け",
                configuredLabel = "設定済み", builtInLabel = "標準", savedLabel = "保存済み", notSetLabel = "未設定",
                clearDownloadedApks = "保存済みAPKを削除", cleanLabel = "空き容量あり",
                storeSection = "ストア情報", sendFeedback = "フィードバックを送る", quickGuideLabel = "クイックスタートガイド", storeVersionLabel = "FORKIX バージョン",
                searchCurrenciesHint = "通貨を検索…", backLabel = "戻る", saveLabel = "保存", cancelLabel = "キャンセル", addLabel = "追加", removeLabel = "削除",
                statusActive = "有効", statusReady = "利用可能", statusOff = "オフ",
                refreshCatalogIndex = "カタログを再取得", syncingLabel = "同期中…",
                simulatePhoneAudit = "アプリ診断をテスト", exportBackupJson = "バックアップJSONを書き出す",
                externalFeedsSection = "外部リポジトリフィード", mountJsonFeed = "JSONフィードを追加",
                availableUpdatesTitle = "利用可能なアップデート", allUpToDateTitle = "すべて最新です",
                allUpToDateSubtitle = "カタログ内のインストール済みアプリに保留中の更新はありません。",
                pendingBuildsTitle = "ビルド待ちのアプリ", upToDateTitle = "最新",
                noSavedAppsTitle = "保存済みアプリはありません", noSavedAppsSubtitle = "気になるアプリをブックマークするとここに表示されます。",
                openSourceFilter = "オープンソース", morpheFilter = "Morphe",
                popularUpgradesTitle = "人気の代替アプリ", openSourceEssentialsTitle = "定番オープンソース", patchedBuildsTitle = "パッチ済みビルド",
                curatedBundlesTitle = "おすすめパック", pickedForYouTitle = "この端末へのおすすめ",
                resultsLabel = "件", sortLabel = "並び替え", sortRecommended = "おすすめ順", sortAZ = "A–Z順", sortZA = "Z–A順",
                sortVerifiedFirst = "認証済み優先", sortInstalledFirst = "インストール済み優先",
                scanPromptTitle = "端末をスキャンしますか？", scanPromptBody = "インストール済みアプリを調べ、有料サブスクやトラッカーの無料代替を提案します。",
                scanNowLabel = "今すぐスキャン", laterLabel = "あとで",
                tutorialBadge = "クイックガイド", tutorialSkip = "スキップ", tutorialNext = "次へ", tutorialDone = "はじめる",
                tutorialStep1Title = "1. ストア — 検索と並び替え", tutorialStep1Body = "アプリ名やキーワードで検索したり、並び替えやおすすめアプリを閲覧できます。",
                tutorialStepMorpheTitle = "2. Morphe — パッチ済みアプリ", tutorialStepMorpheBody = "YouTubeやYT MusicなどのMorpheビルドを予備ミラー付きで入手できます。",
                tutorialStep2Title = "3. 入替 — スキャンと節約診断", tutorialStep2Body = "端末のアプリを診断し、無料代替アプリと年間の節約見込みを確認できます。",
                tutorialStepPlanTitle = "4. プラン — まとめ実行", tutorialStepPlanBody = "選んだアプリを順番にインストールしたり、節約レシートを表示できます。",
                tutorialStep4Title = "5. レーダー — リポジトリ追跡", tutorialStep4Body = "GitHub・GitLab・CodebergのURLを貼るだけで直接リリースを追跡できます。",
                tutorialStep3Title = "6. 更新 — 順番更新とツール", tutorialStep3Body = "アプリを順番に一括更新したり、設定でShizuku自動インストールを有効にできます。",
                btnRetry = "再試行", btnUninstall = "アンインストール", btnAppInfo = "アプリ情報", installedBadge = "インストール済み",
                detailPackageCol = "パッケージ", detailSourceCol = "配布元", detailCategoryCol = "カテゴリ",
                detailWhySwitch = "乗り換える理由", detailPreview = "プレビュー", detailInformation = "詳細情報",
                addToPlan = "プランに追加", inPlanLabel = "プラン済み", apkInfoLabel = "APK情報", sourceLinkLabel = "ソース",
                planSwappedLabel = "入替済み", planEmptyTitle = "プランは空です",
                planEmptyBody = "端末をスキャンするか、各アプリページから代替アプリを追加してください。",
                pendingSwapsTitle = "保留中の入替",
                radarTrackedSuffix = "件を追跡中", radarFilterHint = "追跡中のリポジトリを絞り込む…",
                radarTrackPreReleases = "プレリリースを追跡", radarSwitchToStable = "安定版に切替",
                morpheSearchHint = "Morphe ビルドを検索", morpheCompanionHeading = "パッチ済みアプリに必須",
                morpheReleasesTitle = "リリース", morpheMatchingTitle = "一致するビルド", morpheInstalledOnly = "インストール済みのみ",
                feedbackHint = "改善点やご要望を入力…", feedbackSend = "送信", feedbackSending = "送信中…", feedbackSkip = "スキップ",
                themeLabel = "テーマ", themeLiquidGlass = "Liquid Glass", themeLiquidGlassDesc = "半透明ブラー＆ガラス反射（標準）",
                themeNormal = "ノーマル", themeNormalDesc = "高速ソリッドダーク・軽量",
                themeMaterial = "Material", themeMaterialDesc = "Material 3 トーンダーク・快適",
                abiPreferenceLabel = "インストーラーABI選択", abiRecommendedBadge = "お使いの端末に最適",
                btnInstallCached = "インストール", installReadyTitle = "インストール準備完了",
                reinstallCleanAction = "削除して再インストール", openInstallerAction = "システムインストーラー",
            )
            code.startsWith("zh") -> ForkixStrings(
                tabStore = "商店", tabMorphe = "Morphe", tabUpgrade = "替换", tabPlan = "计划", tabRadar = "雷达", tabUpdates = "更新",
                btnGet = "获取", btnOpen = "打开", btnUpdate = "更新", btnDone = "完成", btnBuilding = "构建中",
                searchPlaceholder = "搜索应用或关键词（如 音乐、浏览器）", featuredTitle = "精选推荐", directoryTitle = "全部应用", allFilter = "全部",
                scanTitle = "扫描设备", yourPlanTitle = "替换计划", executePlan = "执行计划", printReceipt = "查看账单",
                updatesTab = "更新", savedTab = "已收藏", toolsTab = "工具", checkNow = "立即检查", updateAll = "全部更新",
                stopUpdates = "停止更新", storeUpdateBadge = "商店更新",
                welcomeTitle = "欢迎使用 FORKIX", welcomeSubtitle = "选择界面语言和货币，以便估算可节省的费用。",
                languageLabel = "语言", currencyLabel = "货币", continueLabel = "继续",
                settingsTitle = "设置", systemDefaultLabel = "跟随系统",
                appearanceLocaleSection = "外观与语言", uiSounds = "界面音效", volumeLabel = "音量",
                listScrollTicks = "列表滚动提示音", respectSilentDnd = "遵循静音 / 勿扰模式", reduceMotion = "减弱动画",
                installerSafetySection = "安装与安全", shizukuAutoInstall = "Shizuku 静默安装",
                includeUnofficialSavings = "节省计算包含非官方版本", virusTotalApiKey = "VirusTotal API 密钥",
                virusTotalHint = "可选填个人密钥以提高扫描配额。", pasteVtKeyHint = "粘贴 VirusTotal API 密钥",
                configuredLabel = "已配置", builtInLabel = "内置", savedLabel = "已保存", notSetLabel = "未设置",
                clearDownloadedApks = "清理已下载 APK", cleanLabel = "已清理",
                storeSection = "关于商店", sendFeedback = "提交反馈", quickGuideLabel = "新手引导", storeVersionLabel = "FORKIX 版本",
                searchCurrenciesHint = "搜索货币…", backLabel = "返回", saveLabel = "保存", cancelLabel = "取消", addLabel = "添加", removeLabel = "移除",
                statusActive = "已启用", statusReady = "就绪", statusOff = "关闭",
                refreshCatalogIndex = "刷新应用目录", syncingLabel = "同步中…",
                simulatePhoneAudit = "模拟设备诊断", exportBackupJson = "导出备份 JSON",
                externalFeedsSection = "外部仓库订阅源", mountJsonFeed = "添加 JSON 订阅源",
                availableUpdatesTitle = "可用更新", allUpToDateTitle = "全部已是最新版本",
                allUpToDateSubtitle = "已安装的应用暂无可用更新。",
                pendingBuildsTitle = "等待上游构建", upToDateTitle = "已是最新",
                noSavedAppsTitle = "暂无收藏应用", noSavedAppsSubtitle = "浏览时点击收藏，即可在此快速查看。",
                openSourceFilter = "开源", morpheFilter = "Morphe",
                popularUpgradesTitle = "热门替代方案", openSourceEssentialsTitle = "开源装机必备", patchedBuildsTitle = "增强修改版",
                curatedBundlesTitle = "精选合集", pickedForYouTitle = "为你推荐",
                resultsLabel = "个结果", sortLabel = "排序", sortRecommended = "推荐", sortAZ = "A–Z", sortZA = "Z–A",
                sortVerifiedFirst = "已验证优先", sortInstalledFirst = "已安装优先",
                scanPromptTitle = "扫描手机应用？", scanPromptBody = "扫描已安装的应用，发现可免费替代的付费订阅与追踪应用。",
                scanNowLabel = "立即扫描", laterLabel = "稍后",
                tutorialBadge = "快速入门", tutorialSkip = "跳过", tutorialNext = "下一步", tutorialDone = "开始使用",
                tutorialStep1Title = "1. 商店 — 关键词与中文搜索", tutorialStep1Body = "在这里浏览开源和 Morphe 应用、排序筛选，并支持中文关键词（如 音乐、浏览器）搜索。",
                tutorialStepMorpheTitle = "2. Morphe — 增强修改版", tutorialStepMorpheBody = "集中获取 YouTube、YT Music、Reddit 等去广告构建，内置多源镜像保障下载。",
                tutorialStep2Title = "3. 替换 — 扫描与省钱评估", tutorialStep2Body = "扫描已安装的应用，发现免费替代方案并估算全年节省费用。",
                tutorialStepPlanTitle = "4. 计划 — 批量队列安装", tutorialStepPlanBody = "查看替换清单与省钱账单，点击执行即可按顺序逐一安装。",
                tutorialStep4Title = "5. 雷达 — 追踪任意仓库", tutorialStep4Body = "粘贴 GitHub、GitLab 或 Codeberg 仓库链接，直接追踪并安装最新版本。",
                tutorialStep3Title = "6. 更新 — 队列更新与工具", tutorialStep3Body = "按顺序排队更新已安装应用，或在工具页中开启 Shizuku 免确认安装。",
                btnRetry = "重试", btnUninstall = "卸载", btnAppInfo = "应用信息", installedBadge = "已安装",
                detailPackageCol = "包名", detailSourceCol = "来源", detailCategoryCol = "分类",
                detailWhySwitch = "为什么替换", detailPreview = "预览", detailInformation = "应用信息",
                addToPlan = "加入计划", inPlanLabel = "已在计划中", apkInfoLabel = "APK 详情", sourceLinkLabel = "源码仓库",
                planSwappedLabel = "已替换", planEmptyTitle = "替换计划为空",
                planEmptyBody = "扫描设备或在任意应用详情页将其加入计划。",
                pendingSwapsTitle = "待完成替换",
                radarTrackedSuffix = "个已追踪仓库", radarFilterHint = "筛选已追踪仓库…",
                radarTrackPreReleases = "追踪预览版", radarSwitchToStable = "切换至稳定版",
                morpheSearchHint = "搜索 Morphe 构建", morpheCompanionHeading = "修改版应用依赖组件",
                morpheReleasesTitle = "可用版本", morpheMatchingTitle = "匹配结果", morpheInstalledOnly = "仅显示已安装",
                feedbackHint = "分享建议或问题…", feedbackSend = "发送", feedbackSending = "发送中…", feedbackSkip = "跳过",
                themeLabel = "界面主题", themeLiquidGlass = "液态玻璃 (Liquid Glass)", themeLiquidGlassDesc = "半透明毛玻璃光效（默认）",
                themeNormal = "标准纯黑 (Normal)", themeNormalDesc = "无模糊零掉帧，中端机更流畅",
                themeMaterial = "Material 风格", themeMaterialDesc = "Material 3 色调卡片，轻快省电",
                abiPreferenceLabel = "安装包架构 (ABI)", abiRecommendedBadge = "最适合本机",
                btnInstallCached = "安装", installReadyTitle = "已下载可安装",
                reinstallCleanAction = "卸载并重装", openInstallerAction = "系统安装器",
            )
            code.startsWith("hi") -> ForkixStrings(
                tabStore = "स्टोर", tabMorphe = "मोर्फे", tabUpgrade = "अपग्रेड", tabPlan = "प्लान", tabRadar = "रडार", tabUpdates = "अपडेट",
                btnGet = "इंस्टॉल", btnOpen = "खोलें", btnUpdate = "अपडेट", btnDone = "हो गया", btnBuilding = "तैयार हो रहा",
                searchPlaceholder = "ऐप्स या कीवर्ड खोजें", featuredTitle = "खास ऐप्स", directoryTitle = "सभी ऐप्स", allFilter = "सभी",
                scanTitle = "फोन स्कैन करें", yourPlanTitle = "आपका प्लान", executePlan = "प्लान चलाएं", printReceipt = "रसीद देखें",
                updatesTab = "अपडेट", savedTab = "सहेजे गए", toolsTab = "टूल्स", checkNow = "जाँचें", updateAll = "सभी अपडेट करें", stopUpdates = "अपडेट रोकें",
                welcomeTitle = "FORKIX में आपका स्वागत है", welcomeSubtitle = "बचत और टेक्स्ट के लिए भाषा और मुद्रा चुनें।",
                languageLabel = "भाषा", currencyLabel = "मुद्रा", continueLabel = "जारी रखें",
                settingsTitle = "सेटिंग्स", systemDefaultLabel = "सिस्टम डिफ़ॉल्ट",
                appearanceLocaleSection = "दिखावट और भाषा", uiSounds = "यूआई ध्वनि", volumeLabel = "आवाज़",
                listScrollTicks = "स्क्रॉल ध्वनि", respectSilentDnd = "साइलेंट / DND का पालन करें", reduceMotion = "मोशन कम करें",
                installerSafetySection = "इंस्टॉलर और सुरक्षा", shizukuAutoInstall = "Shizuku ऑटो-इंस्टॉल",
                includeUnofficialSavings = "बचत में अनऑफिशियल ऐप्स शामिल करें", virusTotalApiKey = "VirusTotal API कुंजी",
                clearDownloadedApks = "डाउनलोड APK हटाएँ", storeSection = "स्टोर", sendFeedback = "फीडबैक भेजें",
                quickGuideLabel = "शुरुआती गाइड", storeVersionLabel = "FORKIX संस्करण",
                backLabel = "वापस", saveLabel = "सहेजें", cancelLabel = "रद्द करें", addLabel = "जोड़ें", removeLabel = "हटाएँ",
                sortLabel = "क्रम", sortRecommended = "सुझाए गए", sortAZ = "A–Z", sortZA = "Z–A",
                sortVerifiedFirst = "वेरिफाइड पहले", sortInstalledFirst = "इंस्टॉल्ड पहले",
                tutorialBadge = "त्वरित गाइड", tutorialSkip = "छोड़ें", tutorialNext = "आगे", tutorialDone = "शुरू करें",
            )
            code.startsWith("ar") -> ForkixStrings(
                tabStore = "المتجر", tabMorphe = "مورفي", tabUpgrade = "الترقية", tabPlan = "الخطة", tabRadar = "رادار", tabUpdates = "التحديثات",
                btnGet = "تنزيل", btnOpen = "فتح", btnUpdate = "تحديث", btnDone = "تم", btnBuilding = "قيد البناء",
                searchPlaceholder = "ابحث عن التطبيقات", featuredTitle = "المميزة", directoryTitle = "جميع التطبيقات", allFilter = "الكل",
                scanTitle = "فحص الهاتف", yourPlanTitle = "خطتك", executePlan = "تنفيذ الخطة", printReceipt = "عرض الإيصال",
                updatesTab = "التحديثات", savedTab = "المحفوظة", toolsTab = "الأدوات", checkNow = "تحقق الآن", updateAll = "تحديث الكل", stopUpdates = "إيقاف التحديثات",
                welcomeTitle = "مرحباً بك في FORKIX", welcomeSubtitle = "اختر اللغة والعملة المفضلة لحساب التوفير.",
                languageLabel = "اللغة", currencyLabel = "العملة", continueLabel = "متابعة",
                settingsTitle = "الإعدادات", systemDefaultLabel = "افتراضي النظام",
                appearanceLocaleSection = "المظهر واللغة", uiSounds = "أصوات الواجهة", volumeLabel = "مستوى الصوت",
                listScrollTicks = "نقر التمرير", respectSilentDnd = "احترام الوضع الصامت", reduceMotion = "تقليل الحركة",
                installerSafetySection = "المثبت والأمان", shizukuAutoInstall = "تثبيت Shizuku التلقائي",
                clearDownloadedApks = "مسح ملفات APK", storeSection = "المتجر", sendFeedback = "إرسال ملاحظات", quickGuideLabel = "دليل البداية",
                backLabel = "رجوع", saveLabel = "حفظ", cancelLabel = "إلغاء", addLabel = "إضافة", removeLabel = "إزالة",
                sortLabel = "ترتيب", sortRecommended = "الموصى به", sortAZ = "أ-ي", sortZA = "ي-أ",
                tutorialBadge = "دليل سريع", tutorialSkip = "تخطي", tutorialNext = "التالي", tutorialDone = "ابدأ",
            )
            code.startsWith("fr") -> ForkixStrings(
                tabStore = "Boutique", tabMorphe = "Morphe", tabUpgrade = "Remplacer", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Mises à jour",
                btnGet = "OBTENIR", btnOpen = "OUVRIR", btnUpdate = "METTRE À JOUR", btnDone = "FAIT",
                searchPlaceholder = "Rechercher", featuredTitle = "À la une", directoryTitle = "Catalogue", allFilter = "Tout",
                scanTitle = "Analyser", yourPlanTitle = "Votre Plan", executePlan = "Lancer le plan", printReceipt = "Voir le reçu",
                updatesTab = "Mises à jour", savedTab = "Favoris", toolsTab = "Outils", checkNow = "Vérifier", updateAll = "Tout installer", stopUpdates = "Arrêter",
                welcomeTitle = "Bienvenue sur FORKIX", welcomeSubtitle = "Choisissez votre langue et votre devise.",
                languageLabel = "Langue", currencyLabel = "Devise", continueLabel = "Continuer",
                settingsTitle = "Paramètres", systemDefaultLabel = "Système", appearanceLocaleSection = "Apparence et langue",
                uiSounds = "Sons", volumeLabel = "Volume", reduceMotion = "Réduire les animations",
                installerSafetySection = "Installation et sécurité", shizukuAutoInstall = "Installation auto Shizuku",
                clearDownloadedApks = "Nettoyer les APK", storeSection = "Boutique", sendFeedback = "Envoyer un avis", quickGuideLabel = "Guide rapide",
                backLabel = "Retour", saveLabel = "Enregistrer", cancelLabel = "Annuler", addLabel = "Ajouter", removeLabel = "Retirer",
                sortLabel = "Trier", sortRecommended = "Recommandés", sortAZ = "A–Z", sortZA = "Z–A",
                sortVerifiedFirst = "Vérifiées d'abord", sortInstalledFirst = "Installées d'abord",
                tutorialBadge = "GUIDE RAPIDE", tutorialSkip = "Passer", tutorialNext = "Suivant", tutorialDone = "Commencer",
            )
            code.startsWith("de") -> ForkixStrings(
                tabStore = "Store", tabMorphe = "Morphe", tabUpgrade = "Wechseln", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Updates",
                btnGet = "LADEN", btnOpen = "ÖFFNEN", btnUpdate = "UPDATE", btnDone = "FERTIG",
                searchPlaceholder = "Apps suchen", featuredTitle = "Empfohlen", directoryTitle = "Verzeichnis", allFilter = "Alle",
                scanTitle = "Gerät scannen", yourPlanTitle = "Dein Plan", executePlan = "Plan starten", printReceipt = "Beleg anzeigen",
                updatesTab = "Updates", savedTab = "Gespeichert", toolsTab = "Tools", checkNow = "Prüfen", updateAll = "Alle laden", stopUpdates = "Stoppen",
                welcomeTitle = "Willkommen bei FORKIX", welcomeSubtitle = "Wähle Sprache und Währung für Einsparungen.",
                languageLabel = "Sprache", currencyLabel = "Währung", continueLabel = "Weiter",
                settingsTitle = "Einstellungen", systemDefaultLabel = "Systemstandard", appearanceLocaleSection = "Darstellung & Sprache",
                uiSounds = "UI-Töne", volumeLabel = "Lautstärke", reduceMotion = "Bewegung reduzieren",
                installerSafetySection = "Installation & Sicherheit", shizukuAutoInstall = "Shizuku Auto-Install",
                clearDownloadedApks = "APKs löschen", storeSection = "Store", sendFeedback = "Feedback senden", quickGuideLabel = "Kurzanleitung",
                backLabel = "Zurück", saveLabel = "Speichern", cancelLabel = "Abbrechen", addLabel = "Hinzufügen", removeLabel = "Entfernen",
                sortLabel = "Sortieren", sortRecommended = "Empfohlen", sortAZ = "A–Z", sortZA = "Z–A",
                sortVerifiedFirst = "Verifiziert zuerst", sortInstalledFirst = "Installiert zuerst",
                tutorialBadge = "KURZANLEITUNG", tutorialSkip = "Überspringen", tutorialNext = "Weiter", tutorialDone = "Starten",
            )
            code.startsWith("pt") -> ForkixStrings(
                tabStore = "Loja", tabMorphe = "Morphe", tabUpgrade = "Trocar", tabPlan = "Plano", tabRadar = "Radar", tabUpdates = "Atualiz.",
                btnGet = "OBTER", btnOpen = "ABRIR", btnUpdate = "ATUALIZAR", btnDone = "FEITO",
                searchPlaceholder = "Buscar apps", featuredTitle = "Destaques", directoryTitle = "Catálogo", allFilter = "Tudo",
                scanTitle = "Escanear celular", yourPlanTitle = "Seu Plano", executePlan = "Executar plano", printReceipt = "Ver recibo",
                updatesTab = "Atualiz.", savedTab = "Salvos", toolsTab = "Ajustes", checkNow = "Verificar", updateAll = "Atualizar tudo", stopUpdates = "Parar",
                welcomeTitle = "Bem-vindo ao FORKIX", welcomeSubtitle = "Escolha seu idioma e moeda.",
                languageLabel = "Idioma", currencyLabel = "Moeda", continueLabel = "Continuar",
                settingsTitle = "Configurações", systemDefaultLabel = "Padrão do sistema", appearanceLocaleSection = "Aparência e idioma",
                uiSounds = "Sons", volumeLabel = "Volume", reduceMotion = "Reduzir movimento",
                installerSafetySection = "Instalador e segurança", shizukuAutoInstall = "Instalação via Shizuku",
                clearDownloadedApks = "Limpar APKs", storeSection = "Loja", sendFeedback = "Enviar feedback", quickGuideLabel = "Guia rápido",
                backLabel = "Voltar", saveLabel = "Salvar", cancelLabel = "Cancelar", addLabel = "Adicionar", removeLabel = "Remover",
                sortLabel = "Ordenar", sortRecommended = "Recomendados", sortAZ = "A–Z", sortZA = "Z–A",
                tutorialBadge = "GUIA RÁPIDO", tutorialSkip = "Pular", tutorialNext = "Próximo", tutorialDone = "Começar",
            )
            code.startsWith("ru") -> ForkixStrings(
                tabStore = "Магазин", tabMorphe = "Morphe", tabUpgrade = "Замена", tabPlan = "План", tabRadar = "Радар", tabUpdates = "Обновл.",
                btnGet = "СКАЧАТЬ", btnOpen = "ОТКРЫТЬ", btnUpdate = "ОБНОВИТЬ", btnDone = "ГОТОВО",
                searchPlaceholder = "Поиск приложений", featuredTitle = "Рекомендуем", directoryTitle = "Каталог", allFilter = "Все",
                scanTitle = "Сканировать", yourPlanTitle = "Ваш план", executePlan = "Установить все", printReceipt = "Открыть чек",
                updatesTab = "Обновл.", savedTab = "Сохранённое", toolsTab = "Настройки", checkNow = "Проверить", updateAll = "Обновить все", stopUpdates = "Остановить",
                welcomeTitle = "Добро пожаловать", welcomeSubtitle = "Выберите язык и валюту для расчёта экономии.",
                languageLabel = "Язык", currencyLabel = "Валюта", continueLabel = "Продолжить",
                settingsTitle = "Настройки", systemDefaultLabel = "Системный", appearanceLocaleSection = "Вид и язык",
                uiSounds = "Звуки", volumeLabel = "Громкость", reduceMotion = "Уменьшить анимацию",
                installerSafetySection = "Установка и безопасность", shizukuAutoInstall = "Тихая установка Shizuku",
                clearDownloadedApks = "Очистить APK", storeSection = "Магазин", sendFeedback = "Отправить отзыв", quickGuideLabel = "Краткий гид",
                backLabel = "Назад", saveLabel = "Сохранить", cancelLabel = "Отмена", addLabel = "Добавить", removeLabel = "Удалить",
                sortLabel = "Сортировка", sortRecommended = "Рекомендуемые", sortAZ = "А–Я", sortZA = "Я–А",
                tutorialBadge = "ГИД", tutorialSkip = "Пропустить", tutorialNext = "Далее", tutorialDone = "Начать",
            )
            code.startsWith("tr") -> ForkixStrings(
                tabStore = "Mağaza", tabMorphe = "Morphe", tabUpgrade = "Geçiş", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Güncell.",
                btnGet = "YÜKLE", btnOpen = "AÇ", btnUpdate = "GÜNCELLE", btnDone = "TAMAM",
                searchPlaceholder = "Uygulama ara", featuredTitle = "Öne Çıkanlar", directoryTitle = "Dizin", allFilter = "Tümü",
                scanTitle = "Telefonu Tara", yourPlanTitle = "Planın", executePlan = "Planı Başlat", printReceipt = "Fişi Gör",
                updatesTab = "Güncell.", savedTab = "Kaydedilen", toolsTab = "Araçlar", checkNow = "Denetle", updateAll = "Tümünü Güncelle", stopUpdates = "Durdur",
                welcomeTitle = "FORKIX'e Hoş Geldiniz", welcomeSubtitle = "Dil ve para biriminizi seçin.",
                languageLabel = "Dil", currencyLabel = "Para Birimi", continueLabel = "Devam Et",
                settingsTitle = "Ayarlar", systemDefaultLabel = "Sistem Varsayılanı", appearanceLocaleSection = "Görünüm ve Dil",
                uiSounds = "Sesler", volumeLabel = "Ses", reduceMotion = "Hareketi Azalt",
                installerSafetySection = "Kurulum ve Güvenlik", shizukuAutoInstall = "Shizuku Otomatik Kur",
                clearDownloadedApks = "APK Temizle", storeSection = "Mağaza", sendFeedback = "Geri Bildirim", quickGuideLabel = "Hızlı Rehber",
                backLabel = "Geri", saveLabel = "Kaydet", cancelLabel = "İptal", addLabel = "Ekle", removeLabel = "Kaldır",
                sortLabel = "Sırala", sortRecommended = "Önerilen", sortAZ = "A–Z", sortZA = "Z–A",
                tutorialBadge = "REHBER", tutorialSkip = "Atla", tutorialNext = "İleri", tutorialDone = "Başla",
            )
            code.startsWith("ko") -> ForkixStrings(
                tabStore = "스토어", tabMorphe = "Morphe", tabUpgrade = "전환", tabPlan = "플랜", tabRadar = "레이더", tabUpdates = "업데이트",
                btnGet = "받기", btnOpen = "열기", btnUpdate = "업데이트", btnDone = "완료",
                searchPlaceholder = "앱 또는 키워드 검색", featuredTitle = "추천", directoryTitle = "전체 앱", allFilter = "전체",
                scanTitle = "기기 스캔", yourPlanTitle = "내 플랜", executePlan = "플랜 실행", printReceipt = "영수증 보기",
                updatesTab = "업데이트", savedTab = "저장됨", toolsTab = "도구", checkNow = "지금 확인", updateAll = "모두 업데이트", stopUpdates = "중지",
                welcomeTitle = "FORKIX 시작하기", welcomeSubtitle = "언어와 통화를 선택하세요.",
                languageLabel = "언어", currencyLabel = "통화", continueLabel = "계속",
                settingsTitle = "설정", systemDefaultLabel = "시스템 기본값", appearanceLocaleSection = "화면 및 언어",
                uiSounds = "효과음", volumeLabel = "음량", reduceMotion = "모션 줄이기",
                installerSafetySection = "설치 및 보안", shizukuAutoInstall = "Shizuku 자동 설치",
                clearDownloadedApks = "APK 정리", storeSection = "스토어", sendFeedback = "피드백 보내기", quickGuideLabel = "빠른 가이드",
                backLabel = "뒤로", saveLabel = "저장", cancelLabel = "취소", addLabel = "추가", removeLabel = "삭제",
                sortLabel = "정렬", sortRecommended = "추천순", sortAZ = "A–Z", sortZA = "Z–A",
                tutorialBadge = "가이드", tutorialSkip = "건너뛰기", tutorialNext = "다음", tutorialDone = "시작하기",
            )
            code.startsWith("id") -> ForkixStrings(
                tabStore = "Toko", tabMorphe = "Morphe", tabUpgrade = "Ganti", tabPlan = "Rencana", tabRadar = "Radar", tabUpdates = "Pembaruan",
                btnGet = "UNDUH", btnOpen = "BUKA", btnUpdate = "PERBARUI", btnDone = "SELESAI",
                searchPlaceholder = "Cari aplikasi atau kata kunci", featuredTitle = "Unggulan", directoryTitle = "Direktori", allFilter = "Semua",
                scanTitle = "Pindai Ponsel", yourPlanTitle = "Rencana Anda", executePlan = "Jalankan", printReceipt = "Lihat Struk",
                updatesTab = "Pembaruan", savedTab = "Tersimpan", toolsTab = "Alat", checkNow = "Periksa", updateAll = "Perbarui Semua", stopUpdates = "Hentikan",
                welcomeTitle = "Selamat datang di FORKIX", welcomeSubtitle = "Pilih bahasa dan mata uang untuk estimasi hemat.",
                languageLabel = "Bahasa", currencyLabel = "Mata Uang", continueLabel = "Lanjut",
                settingsTitle = "Pengaturan", systemDefaultLabel = "Bawaan Sistem", appearanceLocaleSection = "Tampilan & Bahasa",
                uiSounds = "Suara UI", volumeLabel = "Volume", reduceMotion = "Kurangi Gerakan",
                installerSafetySection = "Pemasang & Keamanan", shizukuAutoInstall = "Instal Otomatis Shizuku",
                clearDownloadedApks = "Hapus APK", storeSection = "Toko", sendFeedback = "Kirim Masukan", quickGuideLabel = "Panduan Cepat",
                backLabel = "Kembali", saveLabel = "Simpan", cancelLabel = "Batal", addLabel = "Tambah", removeLabel = "Hapus",
                sortLabel = "Urutkan", sortRecommended = "Disarankan", sortAZ = "A–Z", sortZA = "Z–A",
                tutorialBadge = "PANDUAN", tutorialSkip = "Lewati", tutorialNext = "Lanjut", tutorialDone = "Mulai",
            )
            code.startsWith("vi") -> ForkixStrings(
                tabStore = "Cửa hàng", tabMorphe = "Morphe", tabUpgrade = "Thay thế", tabPlan = "Kế hoạch", tabRadar = "Radar", tabUpdates = "Cập nhật",
                btnGet = "TẢI", btnOpen = "MỞ", btnUpdate = "CẬP NHẬT", btnDone = "XONG",
                searchPlaceholder = "Tìm ứng dụng", featuredTitle = "Nổi bật", directoryTitle = "Danh mục", allFilter = "Tất cả",
                scanTitle = "Quét máy", yourPlanTitle = "Kế hoạch", executePlan = "Thực hiện", printReceipt = "Xem hóa đơn",
                updatesTab = "Cập nhật", savedTab = "Đã lưu", toolsTab = "Công cụ", checkNow = "Kiểm tra", updateAll = "Cập nhật hết", stopUpdates = "Dừng",
                welcomeTitle = "Chào mừng đến FORKIX", welcomeSubtitle = "Chọn ngôn ngữ và tiền tệ của bạn.",
                languageLabel = "Ngôn ngữ", currencyLabel = "Tiền tệ", continueLabel = "Tiếp tục",
                settingsTitle = "Cài đặt", systemDefaultLabel = "Mặc định hệ thống", appearanceLocaleSection = "Giao diện & Ngôn ngữ",
                uiSounds = "Âm thanh", volumeLabel = "Âm lượng", reduceMotion = "Giảm chuyển động",
                installerSafetySection = "Cài đặt & An toàn", shizukuAutoInstall = "Cài tự động qua Shizuku",
                clearDownloadedApks = "Xóa APK đã tải", storeSection = "Cửa hàng", sendFeedback = "Gửi phản hồi", quickGuideLabel = "Hướng dẫn nhanh",
                backLabel = "Quay lại", saveLabel = "Lưu", cancelLabel = "Hủy", addLabel = "Thêm", removeLabel = "Xóa",
                sortLabel = "Sắp xếp", sortRecommended = "Đề xuất", sortAZ = "A–Z", sortZA = "Z–A",
                tutorialBadge = "HƯỚNG DẪN", tutorialSkip = "Bỏ qua", tutorialNext = "Tiếp", tutorialDone = "Bắt đầu",
            )
            code.startsWith("pl") -> ForkixStrings(
                tabStore = "Sklep", tabMorphe = "Morphe", tabUpgrade = "Zamień", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Aktual.",
                btnGet = "POBIERZ", btnOpen = "OTWÓRZ", btnUpdate = "AKTUALIZUJ", btnDone = "GOTOWE",
                searchPlaceholder = "Szukaj aplikacji", featuredTitle = "Polecane", directoryTitle = "Katalog", allFilter = "Wszystkie",
                scanTitle = "Skanuj telefon", yourPlanTitle = "Twój plan", executePlan = "Uruchom plan", printReceipt = "Pokaż rachunek",
                updatesTab = "Aktual.", savedTab = "Zapisane", toolsTab = "Narzędzia", checkNow = "Sprawdź", updateAll = "Aktualizuj wszystko", stopUpdates = "Zatrzymaj",
                welcomeTitle = "Witaj w FORKIX", welcomeSubtitle = "Wybierz język i walutę.",
                languageLabel = "Język", currencyLabel = "Waluta", continueLabel = "Dalej",
                settingsTitle = "Ustawienia", systemDefaultLabel = "Domyślny systemu", appearanceLocaleSection = "Wygląd i język",
                uiSounds = "Dźwięki", volumeLabel = "Głośność", reduceMotion = "Ogranicz ruch",
                installerSafetySection = "Instalator i bezpieczeństwo", shizukuAutoInstall = "Auto-instalacja Shizuku",
                clearDownloadedApks = "Wyczyść APK", storeSection = "Sklep", sendFeedback = "Wyślij opinię", quickGuideLabel = "Szybki start",
                backLabel = "Wstecz", saveLabel = "Zapisz", cancelLabel = "Anuluj", addLabel = "Dodaj", removeLabel = "Usuń",
                sortLabel = "Sortuj", sortRecommended = "Polecane", sortAZ = "A–Z", sortZA = "Z–A",
                tutorialBadge = "PORADNIK", tutorialSkip = "Pomiń", tutorialNext = "Dalej", tutorialDone = "Zacznij",
            )
            code.startsWith("nl") -> ForkixStrings(
                tabStore = "Winkel", tabMorphe = "Morphe", tabUpgrade = "Vervang", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Updates",
                btnGet = "HAAL", btnOpen = "OPEN", btnUpdate = "UPDATE", btnDone = "KLAAR",
                searchPlaceholder = "Zoek apps", featuredTitle = "Uitgelicht", directoryTitle = "Overzicht", allFilter = "Alle",
                scanTitle = "Scan telefoon", yourPlanTitle = "Jouw plan", executePlan = "Start plan", printReceipt = "Bekijk bon",
                updatesTab = "Updates", savedTab = "Opgeslagen", toolsTab = "Tools", checkNow = "Controleer", updateAll = "Alles updaten", stopUpdates = "Stop",
                welcomeTitle = "Welkom bij FORKIX", welcomeSubtitle = "Kies je taal en valuta.",
                languageLabel = "Taal", currencyLabel = "Valuta", continueLabel = "Doorgaan",
                settingsTitle = "Instellingen", systemDefaultLabel = "Systeemstandaard", appearanceLocaleSection = "Weergave & taal",
                uiSounds = "Geluiden", volumeLabel = "Volume", reduceMotion = "Minder beweging",
                installerSafetySection = "Installatie & veiligheid", shizukuAutoInstall = "Shizuku auto-installatie",
                clearDownloadedApks = "APK's wissen", storeSection = "Winkel", sendFeedback = "Feedback sturen", quickGuideLabel = "Snelstartgids",
                backLabel = "Terug", saveLabel = "Opslaan", cancelLabel = "Annuleer", addLabel = "Toevoegen", removeLabel = "Verwijder",
                sortLabel = "Sorteer", sortRecommended = "Aanbevolen", sortAZ = "A–Z", sortZA = "Z–A",
                tutorialBadge = "GIDS", tutorialSkip = "Overslaan", tutorialNext = "Volgende", tutorialDone = "Starten",
            )
            code.startsWith("uk") -> ForkixStrings(
                tabStore = "Крамниця", tabMorphe = "Morphe", tabUpgrade = "Заміна", tabPlan = "План", tabRadar = "Радар", tabUpdates = "Оновл.",
                btnGet = "ЗАВАНТ.", btnOpen = "ВІДКРИТИ", btnUpdate = "ОНОВИТИ", btnDone = "ГОТОВО",
                searchPlaceholder = "Пошук програм", featuredTitle = "Радимо", directoryTitle = "Каталог", allFilter = "Усі",
                scanTitle = "Сканувати", yourPlanTitle = "Ваш план", executePlan = "Виконати", printReceipt = "Відкрити чек",
                updatesTab = "Оновл.", savedTab = "Збережене", toolsTab = "Інструменти", checkNow = "Перевірити", updateAll = "Оновити все", stopUpdates = "Зупинити",
                welcomeTitle = "Вітаємо у FORKIX", welcomeSubtitle = "Оберіть мову та валюту.",
                languageLabel = "Мова", currencyLabel = "Валюта", continueLabel = "Продовжити",
                settingsTitle = "Налаштування", systemDefaultLabel = "Системна", appearanceLocaleSection = "Вигляд і мова",
                uiSounds = "Звуки", volumeLabel = "Гучність", reduceMotion = "Менше анімації",
                installerSafetySection = "Встановлення та безпека", shizukuAutoInstall = "Авто-встановлення Shizuku",
                clearDownloadedApks = "Очистити APK", storeSection = "Крамниця", sendFeedback = "Надіслати відгук", quickGuideLabel = "Швидкий гід",
                backLabel = "Назад", saveLabel = "Зберегти", cancelLabel = "Скасувати", addLabel = "Додати", removeLabel = "Видалити",
                sortLabel = "Сортування", sortRecommended = "Рекомендовані", sortAZ = "А–Я", sortZA = "Я–А",
                tutorialBadge = "ГІД", tutorialSkip = "Пропустити", tutorialNext = "Далі", tutorialDone = "Почати",
            )
            code.startsWith("bn") -> ForkixStrings(
                tabStore = "স্টোর", tabMorphe = "Morphe", tabUpgrade = "আপগ্রেড", tabPlan = "প্ল্যান", tabRadar = "রাডার", tabUpdates = "আপডেট",
                btnGet = "পান", btnOpen = "খুলুন", btnUpdate = "আপডেট", btnDone = "সম্পন্ন",
                searchPlaceholder = "অ্যাপ খুঁজুন", featuredTitle = "বিশেষ অ্যাপ", directoryTitle = "তালিকা", allFilter = "সব",
                scanTitle = "ফোন স্ক্যান", yourPlanTitle = "আপনার প্ল্যান", executePlan = "চালান", printReceipt = "রসিদ দেখুন",
                updatesTab = "আপডেট", savedTab = "সংরক্ষিত", toolsTab = "টুলস", checkNow = "যাচাই করুন", updateAll = "সব আপডেট করুন", stopUpdates = "থামান",
                welcomeTitle = "FORKIX-এ স্বাগতম", welcomeSubtitle = "আপনার ভাষা ও মুদ্রা নির্বাচন করুন।",
                languageLabel = "ভাষা", currencyLabel = "মুদ্রা", continueLabel = "এগিয়ে যান",
                settingsTitle = "সেটিংস", systemDefaultLabel = "সিস্টেম ডিফল্ট", appearanceLocaleSection = "দৃশ্যমানতা ও ভাষা",
                uiSounds = "ইউআই সাউন্ড", reduceMotion = "মোশন কমান",
                installerSafetySection = "ইনস্টলার ও নিরাপত্তা", shizukuAutoInstall = "Shizuku অটো-ইনস্টল",
                storeSection = "স্টোর", sendFeedback = "মতামত পাঠান", quickGuideLabel = "শুরুর গাইড",
                backLabel = "ফিরুন", saveLabel = "সংরক্ষণ", cancelLabel = "বাতিল",
            )
            code.startsWith("ta") -> ForkixStrings(
                tabStore = "ஸ்டோர்", tabMorphe = "Morphe", tabUpgrade = "மாற்று", tabPlan = "திட்டம்", tabRadar = "ரேடார்", tabUpdates = "புதுப்பிப்பு",
                btnGet = "பெறு", btnOpen = "திற", btnUpdate = "புதுப்பி", btnDone = "முடிந்தது",
                searchPlaceholder = "ஆப்ஸ் தேடு", featuredTitle = "சிறப்பு", directoryTitle = "பட்டியல்", allFilter = "அனைத்தும்",
                scanTitle = "ஸ்கேன் செய்", yourPlanTitle = "உங்கள் திட்டம்", executePlan = "செயல்படுத்து", printReceipt = "ரசீது பார்",
                updatesTab = "புதுப்பிப்பு", savedTab = "சேமித்தவை", toolsTab = "கருவிகள்", checkNow = "சரிபார்", updateAll = "அனைத்தும் புதுப்பி", stopUpdates = "நிறுத்து",
                welcomeTitle = "FORKIX வரவேற்கிறது", welcomeSubtitle = "மொழி மற்றும் நாணயத்தைத் தேர்ந்தெடுக்கவும்.",
                languageLabel = "மொழி", currencyLabel = "நாணயம்", continueLabel = "தொடரவும்",
                settingsTitle = "அமைப்புகள்", systemDefaultLabel = "சிஸ்டம் இயல்புநிலை", appearanceLocaleSection = "தோற்றம் மற்றும் மொழி",
                uiSounds = "ஒலிகள்", reduceMotion = "அசைவைக் குறை",
                installerSafetySection = "நிறுவல் மற்றும் பாதுகாப்பு", shizukuAutoInstall = "Shizuku தானியங்கு நிறுவல்",
                storeSection = "ஸ்டோர்", sendFeedback = "கருத்து அனுப்பு", quickGuideLabel = "வழிகாட்டி",
                backLabel = "பின்", saveLabel = "சேமி", cancelLabel = "ரத்து",
            )
            code.startsWith("te") -> ForkixStrings(
                tabStore = "స్టోర్", tabMorphe = "Morphe", tabUpgrade = "మార్పు", tabPlan = "ప్లాన్", tabRadar = "రాడార్", tabUpdates = "అప్‌డేట్లు",
                btnGet = "పొందండి", btnOpen = "తెరవండి", btnUpdate = "అప్‌డేట్", btnDone = "పూర్తయింది",
                searchPlaceholder = "యాప్‌లను వెతకండి", featuredTitle = "ప్రత్యేకం", directoryTitle = "జాబితా", allFilter = "అన్నీ",
                scanTitle = "ఫోన్ స్కాన్", yourPlanTitle = "మీ ప్లాన్", executePlan = "ప్రారంభించు", printReceipt = "రసీదు చూడండి",
                updatesTab = "అప్‌డేట్లు", savedTab = "సేవ్ చేసినవి", toolsTab = "టూల్స్", checkNow = "తనిఖీ చేయండి", updateAll = "అన్నీ అప్‌డేట్ చేయి", stopUpdates = "ఆపు",
                welcomeTitle = "FORKIXకు స్వాగతం", welcomeSubtitle = "మీ భాష మరియు కరెన్సీని ఎంచుకోండి.",
                languageLabel = "భాష", currencyLabel = "కరెన్సీ", continueLabel = "కొనసాగించు",
                settingsTitle = "సెట్టింగ్‌లు", systemDefaultLabel = "సిస్టమ్ డిఫాల్ట్", appearanceLocaleSection = "రూపం & భాష",
                uiSounds = "శబ్దాలు", reduceMotion = "మోషన్ తగ్గించు",
                installerSafetySection = "ఇన్‌స్టాలర్ & భద్రత", shizukuAutoInstall = "Shizuku ఆటో-ఇన్‌స్టాల్",
                storeSection = "స్టోర్", sendFeedback = "అభిప్రాయం పంపండి", quickGuideLabel = "త్వరిత గైడ్",
                backLabel = "వెనుకకు", saveLabel = "సేవ్", cancelLabel = "రద్దు",
            )
            else -> ForkixStrings()
        }
    }
}
