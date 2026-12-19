package app.handset.store.data.model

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
data class HandsetStrings(
    val tabStore: String = "Store",
    val tabMorphe: String = "Morphe",
    val tabUpgrade: String = "Upgrade",
    val tabPlan: String = "Plan",
    val tabRadar: String = "Radar",
    val tabUpdates: String = "Updates",
    val btnGet: String = "GET",
    val btnOpen: String = "OPEN",
    val btnUpdate: String = "UPDATE",
    val btnDone: String = "DONE",
    val btnBuilding: String = "BUILDING",
    val searchPlaceholder: String = "Search apps",
    val featuredTitle: String = "Featured",
    val directoryTitle: String = "Directory",
    val allFilter: String = "All",
    val scanTitle: String = "Scan Phone",
    val yourPlanTitle: String = "Your Plan",
    val executePlan: String = "Execute Plan",
    val printReceipt: String = "Print Receipt",
    val updatesTab: String = "Updates",
    val savedTab: String = "Saved",
    val toolsTab: String = "Tools",
    val checkNow: String = "Check Now",
    val updateAll: String = "Update All",
    val storeUpdateBadge: String = "STORE UPDATE",
    val welcomeTitle: String = "Welcome to handset.",
    val welcomeSubtitle: String = "Choose your preferred language and currency for savings estimates.",
    val languageLabel: String = "Language",
    val currencyLabel: String = "Currency",
    val continueLabel: String = "Continue",
)

object LanguageCatalog {
    val SUPPORTED: List<LanguageOption> = listOf(
        LanguageOption("", "System Default", "Auto"),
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
            SUPPORTED.any { it.tag.equals(lang, true) } -> lang
            else -> "en"
        }
    }

    fun isRtl(tag: String): Boolean {
        val eff = resolveTag(tag).substringBefore('-').lowercase(Locale.ROOT)
        return eff in RTL_CODES
    }

    fun displayName(tag: String): String =
        SUPPORTED.firstOrNull { it.tag == tag }?.nativeName ?: "System Default"

    fun stringsFor(tag: String): HandsetStrings {
        val code = resolveTag(tag).lowercase(Locale.ROOT)
        return when {
            code.startsWith("hi") -> HandsetStrings(
                tabStore = "स्टोर", tabMorphe = "मोर्फे", tabUpgrade = "अपग्रेड", tabPlan = "प्लान", tabRadar = "रडार", tabUpdates = "अपडेट",
                btnGet = "इंस्टॉल", btnOpen = "खोलें", btnUpdate = "अपडेट", btnDone = "हो गया", btnBuilding = "तैयार हो रहा",
                searchPlaceholder = "ऐप्स खोजें", featuredTitle = "खास ऐप्स", directoryTitle = "सभी ऐप्स", allFilter = "सभी",
                scanTitle = "फोन स्कैन करें", yourPlanTitle = "आपका प्लान", executePlan = "प्लान चलाएं", printReceipt = "रसीद देखें",
                updatesTab = "अपडेट", savedTab = "सहेजे गए", toolsTab = "टूल्स", checkNow = "जाँचें", updateAll = "सभी अपडेट करें",
                welcomeTitle = "handset. में आपका स्वागत है", welcomeSubtitle = "बचत और टेक्स्ट के लिए भाषा और मुद्रा चुनें।",
                languageLabel = "भाषा", currencyLabel = "मुद्रा", continueLabel = "जारी रखें",
            )
            code.startsWith("ar") -> HandsetStrings(
                tabStore = "المتجر", tabMorphe = "مورفي", tabUpgrade = "الترقية", tabPlan = "الخطة", tabRadar = "رادار", tabUpdates = "التحديثات",
                btnGet = "تنزيل", btnOpen = "فتح", btnUpdate = "تحديث", btnDone = "تم", btnBuilding = "قيد البناء",
                searchPlaceholder = "ابحث عن التطبيقات", featuredTitle = "المميزة", directoryTitle = "جميع التطبيقات", allFilter = "الكل",
                scanTitle = "فحص الهاتف", yourPlanTitle = "خطتك", executePlan = "تنفيذ الخطة", printReceipt = "عرض الإيصال",
                updatesTab = "التحديثات", savedTab = "المحفوظة", toolsTab = "الأدوات", checkNow = "تحقق الآن", updateAll = "تحديث الكل",
                welcomeTitle = "مرحباً بك في handset.", welcomeSubtitle = "اختر اللغة والعملة المفضلة لحساب التوفير.",
                languageLabel = "اللغة", currencyLabel = "العملة", continueLabel = "متابعة",
            )
            code.startsWith("es") -> HandsetStrings(
                tabStore = "Tienda", tabMorphe = "Morphe", tabUpgrade = "Mejorar", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Actualiz.",
                btnGet = "OBTENER", btnOpen = "ABRIR", btnUpdate = "ACTUALIZAR", btnDone = "LISTO",
                searchPlaceholder = "Buscar apps", featuredTitle = "Destacados", directoryTitle = "Directorio", allFilter = "Todo",
                scanTitle = "Escanear teléfono", yourPlanTitle = "Tu Plan", executePlan = "Ejecutar plan", printReceipt = "Ver recibo",
                updatesTab = "Actualiz.", savedTab = "Guardados", toolsTab = "Ajustes", checkNow = "Buscar", updateAll = "Actualizar todo",
                welcomeTitle = "Bienvenido a handset.", welcomeSubtitle = "Elige tu idioma y moneda para calcular ahorros.",
                languageLabel = "Idioma", currencyLabel = "Moneda", continueLabel = "Continuar",
            )
            code.startsWith("fr") -> HandsetStrings(
                tabStore = "Boutique", tabMorphe = "Morphe", tabUpgrade = "Remplacer", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Mises à jour",
                btnGet = "OBTENIR", btnOpen = "OUVRIR", btnUpdate = "METTRE À JOUR", btnDone = "FAIT",
                searchPlaceholder = "Rechercher", featuredTitle = "À la une", directoryTitle = "Catalogue", allFilter = "Tout",
                scanTitle = "Analyser", yourPlanTitle = "Votre Plan", executePlan = "Lancer le plan", printReceipt = "Voir le reçu",
                updatesTab = "Mises à jour", savedTab = "Favoris", toolsTab = "Outils", checkNow = "Vérifier", updateAll = "Tout installer",
                welcomeTitle = "Bienvenue sur handset.", welcomeSubtitle = "Choisissez votre langue et votre devise.",
                languageLabel = "Langue", currencyLabel = "Devise", continueLabel = "Continuer",
            )
            code.startsWith("de") -> HandsetStrings(
                tabStore = "Store", tabMorphe = "Morphe", tabUpgrade = "Wechseln", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Updates",
                btnGet = "LADEN", btnOpen = "ÖFFNEN", btnUpdate = "UPDATE", btnDone = "FERTIG",
                searchPlaceholder = "Apps suchen", featuredTitle = "Empfohlen", directoryTitle = "Verzeichnis", allFilter = "Alle",
                scanTitle = "Gerät scannen", yourPlanTitle = "Dein Plan", executePlan = "Plan starten", printReceipt = "Beleg anzeigen",
                updatesTab = "Updates", savedTab = "Gespeichert", toolsTab = "Tools", checkNow = "Prüfen", updateAll = "Alle laden",
                welcomeTitle = "Willkommen bei handset.", welcomeSubtitle = "Wähle Sprache und Währung für Einsparungen.",
                languageLabel = "Sprache", currencyLabel = "Währung", continueLabel = "Weiter",
            )
            code.startsWith("pt") -> HandsetStrings(
                tabStore = "Loja", tabMorphe = "Morphe", tabUpgrade = "Trocar", tabPlan = "Plano", tabRadar = "Radar", tabUpdates = "Atualiz.",
                btnGet = "OBTER", btnOpen = "ABRIR", btnUpdate = "ATUALIZAR", btnDone = "FEITO",
                searchPlaceholder = "Buscar apps", featuredTitle = "Destaques", directoryTitle = "Catálogo", allFilter = "Tudo",
                scanTitle = "Escanear celular", yourPlanTitle = "Seu Plano", executePlan = "Executar plano", printReceipt = "Ver recibo",
                updatesTab = "Atualiz.", savedTab = "Salvos", toolsTab = "Ajustes", checkNow = "Verificar", updateAll = "Atualizar tudo",
                welcomeTitle = "Bem-vindo ao handset.", welcomeSubtitle = "Escolha seu idioma e moeda.",
                languageLabel = "Idioma", currencyLabel = "Moeda", continueLabel = "Continuar",
            )
            code.startsWith("ru") -> HandsetStrings(
                tabStore = "Магазин", tabMorphe = "Morphe", tabUpgrade = "Замена", tabPlan = "План", tabRadar = "Радар", tabUpdates = "Обновл.",
                btnGet = "СКАЧАТЬ", btnOpen = "ОТКРЫТЬ", btnUpdate = "ОБНОВИТЬ", btnDone = "ГОТОВО",
                searchPlaceholder = "Поиск приложений", featuredTitle = "Рекомендуем", directoryTitle = "Каталог", allFilter = "Все",
                scanTitle = "Сканировать", yourPlanTitle = "Ваш план", executePlan = "Установить все", printReceipt = "Открыть чек",
                updatesTab = "Обновл.", savedTab = "Сохранённое", toolsTab = "Настройки", checkNow = "Проверить", updateAll = "Обновить все",
                welcomeTitle = "Добро пожаловать", welcomeSubtitle = "Выберите язык и валюту для расчёта экономии.",
                languageLabel = "Язык", currencyLabel = "Валюта", continueLabel = "Продолжить",
            )
            code.startsWith("tr") -> HandsetStrings(
                tabStore = "Mağaza", tabMorphe = "Morphe", tabUpgrade = "Geçiş", tabPlan = "Plan", tabRadar = "Radar", tabUpdates = "Güncell.",
                btnGet = "YÜKLE", btnOpen = "AÇ", btnUpdate = "GÜNCELLE", btnDone = "TAMAM",
                searchPlaceholder = "Uygulama ara", featuredTitle = "Öne Çıkanlar", directoryTitle = "Dizin", allFilter = "Tümü",
                scanTitle = "Telefonu Tara", yourPlanTitle = "Planın", executePlan = "Planı Başlat", printReceipt = "Fişi Gör",
                updatesTab = "Güncell.", savedTab = "Kaydedilen", toolsTab = "Araçlar", checkNow = "Denetle", updateAll = "Tümünü Güncelle",
                welcomeTitle = "handset.'e Hoş Geldiniz", welcomeSubtitle = "Dil ve para biriminizi seçin.",
                languageLabel = "Dil", currencyLabel = "Para Birimi", continueLabel = "Devam Et",
            )
            code.startsWith("ja") -> HandsetStrings(
                tabStore = "ストア", tabMorphe = "Morphe", tabUpgrade = "入替", tabPlan = "プラン", tabRadar = "レーダー", tabUpdates = "更新",
                btnGet = "入手", btnOpen = "開く", btnUpdate = "更新", btnDone = "完了",
                searchPlaceholder = "アプリを検索", featuredTitle = "おすすめ", directoryTitle = "一覧", allFilter = "すべて",
                scanTitle = "端末をスキャン", yourPlanTitle = "プラン", executePlan = "一括実行", printReceipt = "レシートを見る",
                updatesTab = "更新", savedTab = "保存済み", toolsTab = "ツール", checkNow = "確認", updateAll = "すべて更新",
                welcomeTitle = "handset. へようこそ", welcomeSubtitle = "言語と通貨を選択してください。",
                languageLabel = "言語", currencyLabel = "通貨", continueLabel = "続ける",
            )
            code.startsWith("ko") -> HandsetStrings(
                tabStore = "스토어", tabMorphe = "Morphe", tabUpgrade = "전환", tabPlan = "플랜", tabRadar = "레이더", tabUpdates = "업데이트",
                btnGet = "받기", btnOpen = "열기", btnUpdate = "업데이트", btnDone = "완료",
                searchPlaceholder = "앱 검색", featuredTitle = "추천", directoryTitle = "전체 앱", allFilter = "전체",
                scanTitle = "기기 스캔", yourPlanTitle = "내 플랜", executePlan = "플랜 실행", printReceipt = "영수증 보기",
                updatesTab = "업데이트", savedTab = "저장됨", toolsTab = "도구", checkNow = "지금 확인", updateAll = "모두 업데이트",
                welcomeTitle = "handset. 시작하기", welcomeSubtitle = "언어와 통화를 선택하세요.",
                languageLabel = "언어", currencyLabel = "통화", continueLabel = "계속",
            )
            code.startsWith("zh") -> HandsetStrings(
                tabStore = "商店", tabMorphe = "Morphe", tabUpgrade = "替换", tabPlan = "计划", tabRadar = "雷达", tabUpdates = "更新",
                btnGet = "获取", btnOpen = "打开", btnUpdate = "更新", btnDone = "完成",
                searchPlaceholder = "搜索应用", featuredTitle = "精选推荐", directoryTitle = "全部应用", allFilter = "全部",
                scanTitle = "扫描设备", yourPlanTitle = "替换计划", executePlan = "执行计划", printReceipt = "查看账单",
                updatesTab = "更新", savedTab = "已收藏", toolsTab = "工具", checkNow = "立即检查", updateAll = "全部更新",
                welcomeTitle = "欢迎使用 handset.", welcomeSubtitle = "选择语言和货币以估算节省金额。",
                languageLabel = "语言", currencyLabel = "货币", continueLabel = "继续",
            )
            else -> HandsetStrings()
        }
    }
}
