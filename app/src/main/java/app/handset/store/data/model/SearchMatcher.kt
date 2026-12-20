package app.handset.store.data.model

import java.util.Locale

/**
 * Tokenized, multilingual (including CJK), and semantic-keyword app search + ranking.
 */
object SearchMatcher {
    private val ALIAS_GROUPS: List<Pair<List<String>, List<String>>> = listOf(
        listOf("音乐", "听歌", "歌曲", "音频", "音乐播放器", "音楽", "음악", "music", "audio", "mp3", "song", "podcast") to
            listOf("music", "audio", "mp3", "spotify", "podcast", "player", "sound", "equalizer"),
        listOf("视频", "影视", "电影", "追剧", "看剧", "电视", "直播", "動画", "비디오", "video", "movie", "stream") to
            listOf("video", "youtube", "media", "stream", "movie", "tv", "player"),
        listOf("动漫", "动画", "番剧", "アニメ", "애니", "anime") to
            listOf("anime", "anilist", "stream", "episode"),
        listOf("漫画", "小说", "阅读", "电子书", "看书", "マンガ", "漫画アプリ", "만화", "manga", "comic", "ebook", "novel") to
            listOf("manga", "comic", "reading", "reader", "book", "epub", "novel"),
        listOf("浏览器", "上网", "网页", "ブラウザ", "브라우저", "browser", "web") to
            listOf("browser", "browsers", "web", "chromium", "firefox", "gecko"),
        listOf("笔记", "记事", "备忘", "待办", "日程", "清单", "メモ", "ノート", "노트", "notes", "todo") to
            listOf("notes", "markdown", "productivity", "todo", "task", "calendar", "journal"),
        listOf("文件", "文件管理", "压缩", "解压", "清理", "ファイル", "파일", "file", "cleaner", "archive") to
            listOf("file", "explorer", "storage", "cleaner", "archive", "rar", "zip"),
        listOf("相册", "图片", "照片", "相机", "修图", "拍照", "写真", "カメラ", "사진", "카메라", "gallery", "camera", "photo") to
            listOf("gallery", "photo", "camera", "image", "editor"),
        listOf("隐私", "安全", "密码", "验证", "加密", "去广告", "广告拦截", "プライバシー", "セキュリティ", "보안", "privacy", "adblock", "2fa", "totp") to
            listOf("privacy", "security", "password", "auth", "authenticator", "firewall", "adblock", "vault"),
        listOf("梯子", "代理", "翻墙", "科学上网", "网络", "vpn", "proxy", "dns") to
            listOf("vpn", "proxy", "dns", "network", "v2ray", "wireguard", "tor"),
        listOf("地图", "导航", "地図", "지도", "map", "maps", "gps") to
            listOf("maps", "navigation", "gps", "osm", "offline"),
        listOf("天气", "天気", "날씨", "weather") to
            listOf("weather", "forecast"),
        listOf("翻译", "词典", "翻訳", "번역", "translate", "dictionary") to
            listOf("translate", "translation", "dictionary", "language"),
        listOf("下载", "磁力", "torrent", "download", "ytdl") to
            listOf("download", "downloader", "torrent", "yt-dlp"),
        listOf("社交", "聊天", "通讯", "论坛", "チャット", "소셜", "chat", "messenger", "social") to
            listOf("social", "chat", "messenger", "telegram", "reddit", "discord", "mastodon"),
        listOf("谷歌商店", "应用商店", "playstore", "play store", "google play", "ストア", "스토어", "store") to
            listOf("store", "aurora", "fdroid", "obtainium", "market", "play"),
        listOf("开源", "foss", "open source", "opensource") to
            listOf("foss", "open", "gpl", "mit", "apache"),
        listOf("修改", "破解", "增强", "去广告版", "morphe", "revanced", "mod", "patched") to
            listOf("morphe", "revanced", "piko", "unofficial", "patched"),
        listOf("办公", "文档", "office", "pdf", "scan", "scanner") to
            listOf("office", "pdf", "document", "scanner", "scan"),
        listOf("健身", "运动", "健康", "学習", "学习", "背单词", "fitness", "workout", "health") to
            listOf("health", "fitness", "workout", "strava", "learn", "education"),
    )

    fun semanticTagsFor(app: HandsetAppItem): String {
        val sb = StringBuilder()
        sb.append(app.category.id).append(' ').append(app.category.label).append(' ')
        sb.append(app.upgradeCategory.label).append(' ')
        if (app.replaces.isNotEmpty()) {
            sb.append(app.replaces.joinToString(" ")).append(' ')
        }
        sb.append(app.license).append(' ')
        when (app.category) {
            StoreCategory.MUSIC -> sb.append("music audio song mp3 player streaming ")
            StoreCategory.MEDIA -> sb.append("media video stream movie tv player ")
            StoreCategory.BROWSERS -> sb.append("browser web internet search ")
            StoreCategory.PRIVACY -> sb.append("privacy security vpn password auth firewall adblock ")
            StoreCategory.READING, StoreCategory.MANGA -> sb.append("reading book manga comic novel epub pdf ")
            StoreCategory.ANIME -> sb.append("anime video stream ")
            StoreCategory.PRODUCTIVITY -> sb.append("productivity notes todo task office pdf ")
            StoreCategory.HEALTH -> sb.append("health fitness workout ")
            StoreCategory.EDUCATION -> sb.append("education learn study language ")
            StoreCategory.DEVELOPMENT -> sb.append("development code git terminal ")
            else -> {}
        }
        val lowerName = "${app.id} ${app.name} ${app.summary}".lowercase(Locale.ROOT)
        if ("aurora" in lowerName || "obtainium" in lowerName || "droid-ify" in lowerName || "neo-store" in lowerName) {
            sb.append("play store playstore google play market app store ")
        }
        if ("spotify" in lowerName || "yt music" in lowerName || "music" in lowerName || "mp3" in lowerName) {
            sb.append("music audio player streaming ")
        }
        if ("map" in lowerName || "osmand" in lowerName || "organic" in lowerName) {
            sb.append("maps navigation gps ")
        }
        return sb.toString().lowercase(Locale.ROOT)
    }

    private fun expandQueryAliases(q: String): List<String> {
        val expanded = LinkedHashSet<String>()
        for ((triggers, targets) in ALIAS_GROUPS) {
            if (triggers.any { t -> q.contains(t) }) {
                expanded.addAll(targets)
            }
        }
        return expanded.toList()
    }

    fun matches(app: HandsetAppItem, rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return true
        val blob = app.searchBlob
        if (blob.contains(q)) return true

        val aliases = expandQueryAliases(q)
        if (aliases.any { blob.contains(it) }) return true

        val tokens = q.split(Regex("""[\s,+/|_-]+""")).filter { it.length >= 2 }
        if (tokens.size >= 2 && tokens.all { tok -> blob.contains(tok) }) return true

        return false
    }

    fun score(app: HandsetAppItem, rawQuery: String): Int {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return 0
        val cleanName = app.name.removeSuffix("*").lowercase(Locale.ROOT)
        var s = 0
        when {
            cleanName == q -> s += 1000
            cleanName.startsWith(q) -> s += 650
            cleanName.contains(q) -> s += 420
        }
        if (app.replacesLabel.lowercase(Locale.ROOT).contains(q)) s += 260
        if (app.category.label.lowercase(Locale.ROOT).contains(q) || app.category.id == q) s += 220
        if (app.author.lowercase(Locale.ROOT).contains(q)) s += 160
        if (app.summary.lowercase(Locale.ROOT).contains(q)) s += 120
        val aliases = expandQueryAliases(q)
        if (aliases.isNotEmpty()) {
            val aliasHits = aliases.count { app.searchBlob.contains(it) }
            if (aliasHits > 0) s += 180 + aliasHits * 30
            if (app.category.id in aliases) s += 180
        }
        if (app.isRecommended) s += 40
        if (app.isCurated) s += 20
        return s
    }

    /** Shared sort implementation for Store and Morphe directories (0=Recommended, 1=A-Z, 2=Z-A, 3=Verified, 4=Installed). */
    fun sortApps(
        apps: List<HandsetAppItem>,
        sortMode: Int,
        searchQuery: String,
        installedPackageNames: Set<String>,
    ): List<HandsetAppItem> {
        val q = searchQuery.trim()
        return when {
            q.isNotEmpty() && sortMode == 0 -> apps.sortedByDescending { score(it, q) }
            sortMode == 1 -> apps.sortedBy { it.name.removeSuffix("*").lowercase(Locale.ROOT) }
            sortMode == 2 -> apps.sortedByDescending { it.name.removeSuffix("*").lowercase(Locale.ROOT) }
            sortMode == 3 -> apps.sortedWith(
                compareBy<HandsetAppItem> { it.trustTier.ordinal }
                    .thenByDescending { it.isRecommended }
                    .thenBy { it.name.removeSuffix("*").lowercase(Locale.ROOT) },
            )
            sortMode == 4 -> apps.sortedWith(
                compareByDescending<HandsetAppItem> { it.packageName in installedPackageNames }
                    .thenByDescending { it.isRecommended }
                    .thenBy { it.name.removeSuffix("*").lowercase(Locale.ROOT) },
            )
            else -> apps.sortedWith(
                compareByDescending<HandsetAppItem> { it.isRecommended }
                    .thenByDescending { it.isCurated }
                    .thenBy { it.name.removeSuffix("*").lowercase(Locale.ROOT) },
            )
        }
    }
}
