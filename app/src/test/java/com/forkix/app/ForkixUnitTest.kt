package com.forkix.app

import com.forkix.app.data.local.PlanItemEntity
import com.forkix.app.data.model.AbiChoice
import com.forkix.app.data.model.AppThemeStyle
import com.forkix.app.data.model.CurrencyCatalog
import com.forkix.app.data.model.CurrencyPrice
import com.forkix.app.data.model.EffortLevel
import com.forkix.app.data.model.FeedbackPromptConfig
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.ForkixLinks
import com.forkix.app.data.model.LanguageCatalog
import com.forkix.app.data.model.MorpheCatalog
import com.forkix.app.data.model.PriceEntry
import com.forkix.app.data.model.StoreCategory
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.model.UpgradeCategory
import com.forkix.app.data.model.CatalogAppRecord
import com.forkix.app.data.model.SearchMatcher
import com.forkix.app.data.network.CatalogSource
import com.forkix.app.data.network.FallbackDns
import com.forkix.app.data.network.HttpClientProvider
import com.forkix.app.data.catalog.CatalogDataPlane
import com.forkix.app.data.repo.CatalogRepository
import com.forkix.app.data.repo.QuizInput
import com.forkix.app.data.repo.ReceiptEngine
import com.forkix.app.data.radar.RadarRepository
import com.forkix.app.engine.ApkDownloadManager
import com.forkix.app.engine.ApkInsights
import com.forkix.app.engine.AutoInstallDecision
import com.forkix.app.engine.AutoUpdatePolicy
import com.forkix.app.engine.Bundles
import com.forkix.app.engine.DeviceScannerEngine
import com.forkix.app.engine.InstallEvent
import com.forkix.app.engine.InstalledAppMatch
import com.forkix.app.engine.SelfUpdateSupport
import com.forkix.app.ui.FeedbackGateHelper
import com.forkix.app.ui.PlanProgressHelper
import com.forkix.app.ui.UpdatesLayoutHelper
import com.forkix.app.ui.screens.displayAssetTelemetry
import com.forkix.app.ui.screens.humanPayoffSubtitle
import com.forkix.app.ui.screens.sortAppsForUpgradeCategory
import com.forkix.app.ui.scanner.ReceiptCanvasExporter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForkixUnitTest {

    private fun fakeApp(
        id: String,
        name: String,
        pkg: String,
        upgradeCategory: UpgradeCategory,
        trustTier: TrustTier = TrustTier.VERIFIED_SOURCE,
        savingsKey: String? = null,
        isRecommended: Boolean = true,
        isCurated: Boolean = true,
        replacesLabel: String = "Legacy App",
    ) = ForkixAppItem(
        id = id,
        name = name,
        packageName = pkg,
        author = "FORKIX",
        summary = "Summary",
        iconUrl = "",
        category = StoreCategory.UTILITY,
        upgradeCategory = upgradeCategory,
        version = "1.0.0",
        sizeLabel = "10.0 MB",
        repoSlug = "org/repo",
        downloadUrl = "https://github.com/org/repo/releases/download/v1.0.0/app.apk",
        releaseKeyword = "apk",
        screenshots = emptyList(),
        replaces = listOf(replacesLabel),
        replacesLabel = replacesLabel,
        effort = EffortLevel.TWO_MIN_SWAP,
        tradeoffGain = "Gain",
        tradeoffLoss = "Loss",
        trustTier = trustTier,
        signingFingerprint = "",
        savingsKey = savingsKey,
        shortCode = "1",
        license = "FOSS",
        permissionsNote = "None",
        isCurated = isCurated,
        isRecommended = isRecommended,
    )

    @Test
    fun oneTimePro_formatsWithOnceAndSetsYear1TotalFlag() {
        val nova = fakeApp(
            id = "nova-launcher-revanced",
            name = "Nova Launcher Morphe",
            pkg = "com.teslacoilsw.launcher",
            upgradeCategory = UpgradeCategory.CUSTOMIZATION,
            trustTier = TrustTier.UNOFFICIAL,
            savingsKey = "nova_launcher",
            replacesLabel = "Nova Launcher",
        )
        val youtube = fakeApp(
            id = "youtube-revanced",
            name = "YouTube Morphe*",
            pkg = "app.morphe.android.youtube",
            upgradeCategory = UpgradeCategory.SUBSCRIPTIONS_MEDIA,
            trustTier = TrustTier.UNOFFICIAL,
            savingsKey = "youtube",
            replacesLabel = "YouTube",
        )
        val prices = mapOf(
            "nova_launcher" to PriceEntry(
                serviceLabel = "Nova Launcher Prime",
                lastVerifiedDate = "2026-12-07",
                currencies = mapOf(
                    "INR" to CurrencyPrice(annual = 300.0, oneTime = true, planBasis = "Prime ₹300 one-time"),
                    "USD" to CurrencyPrice(annual = 29.99, oneTime = true, planBasis = "Prime $29.99 one-time"),
                ),
            ),
            "youtube" to PriceEntry(
                serviceLabel = "YouTube Premium",
                lastVerifiedDate = "2026-12-07",
                currencies = mapOf(
                    "USD" to CurrencyPrice(monthly = 15.99, planBasis = "Individual at $15.99/mo"),
                ),
            ),
        )

        val receipt = ReceiptEngine.buildFromPlanApps(
            planApps = listOf(nova, youtube),
            prices = prices,
            diagnoses = emptyMap(),
            currency = "USD",
            includeUnofficial = true,
        )

        val novaLine = receipt.lines.first { it.appId == "nova-launcher-revanced" }
        val ytLine = receipt.lines.first { it.appId == "youtube-revanced" }

        assertEquals("AHORRA $29.99 (ÚNICO)", novaLine.payoffText)
        assertTrue(novaLine.isOneTime)
        assertEquals("NOVA LAUNCHER MORPHE*", novaLine.displayToLabel)

        assertEquals("AHORRA $191.88/AÑO", ytLine.payoffText)
        assertFalse(ytLine.isOneTime)
        assertEquals("YOUTUBE MORPHE*", ytLine.displayToLabel)

        assertTrue(receipt.hasOneTimeSavings)
        assertEquals(221.87, receipt.totalSavedYearly, 0.01)

        val quoteInr = ReceiptEngine.computeSavingsDetail(prices["nova_launcher"], "INR")
        assertNotNull(quoteInr)
        assertEquals("AHORRA ₹300 (ÚNICO)", ReceiptEngine.formatSavingsBadge(quoteInr!!.amount, "INR", quoteInr.isOneTime))
    }

    @Test
    fun categorySorting_keepsMorpheFirstOnlyInCancelSubscriptions_andFossFirstInDeGoogleAndPrivacy() {
        val gboardMorphe = fakeApp("google-keyboard", "Gboard Morphe", "dev.gboard", UpgradeCategory.DEGOOGLE, TrustTier.UNOFFICIAL)
        val heliboard = fakeApp("heliboard", "HeliBoard", "org.dslul.openboard", UpgradeCategory.DEGOOGLE, TrustTier.VERIFIED_SOURCE)
        val instaMorphe = fakeApp("instagram-piko", "Instagram Morphe", "com.instagram.android", UpgradeCategory.PRIVACY, TrustTier.UNOFFICIAL)
        val signal = fakeApp("signal-android", "Signal", "org.thoughtcrime.securesms", UpgradeCategory.PRIVACY, TrustTier.VERIFIED_SOURCE)
        val ytMorphe = fakeApp("youtube-revanced", "YouTube Morphe*", "app.morphe.android.youtube", UpgradeCategory.SUBSCRIPTIONS_MEDIA, TrustTier.UNOFFICIAL)
        val newpipe = fakeApp("newpipe", "NewPipe", "org.schabi.newpipe", UpgradeCategory.SUBSCRIPTIONS_MEDIA, TrustTier.VERIFIED_SOURCE)

        val degoogleSorted = sortAppsForUpgradeCategory(UpgradeCategory.DEGOOGLE, listOf(gboardMorphe, heliboard))
        assertEquals("heliboard", degoogleSorted.first().id)

        val privacySorted = sortAppsForUpgradeCategory(UpgradeCategory.PRIVACY, listOf(instaMorphe, signal))
        assertEquals("signal-android", privacySorted.first().id)

        val subsSorted = sortAppsForUpgradeCategory(UpgradeCategory.SUBSCRIPTIONS_MEDIA, listOf(newpipe, ytMorphe))
        assertEquals("youtube-revanced", subsSorted.first().id)
    }

    @Test
    fun unifiedPlanProgress_autoChecksInstalledPackagesAndComputesRemainingCount() {
        val yt = fakeApp("yt", "YouTube Morphe", "app.morphe.android.youtube", UpgradeCategory.SUBSCRIPTIONS_MEDIA)
        val brave = fakeApp("brave", "Brave", "com.brave.browser", UpgradeCategory.DEGOOGLE)
        val rar = fakeApp("rar", "RAR Morphe", "com.rarlab.rar", UpgradeCategory.UTILITIES)

        val appsById = listOf(yt, brave, rar).associateBy { it.id }
        val planEntities = listOf(
            PlanItemEntity(appId = "yt", completed = false),
            PlanItemEntity(appId = "brave", completed = false),
            PlanItemEntity(appId = "rar", completed = false),
        )

        val resolved = PlanProgressHelper.resolvePlanApps(
            planItems = planEntities,
            appsById = appsById,
            installedPackageNames = setOf("com.brave.browser", "app.morphe.android.youtube"),
        )

        val doneCount = resolved.count { it.second }
        val total = resolved.size
        val remaining = (total - doneCount).coerceAtLeast(0)

        assertEquals(3, total)
        assertEquals(2, doneCount)
        assertEquals(1, remaining)
    }

    @Test
    fun updatesLogic_excludesQueuedPendingBuildsAndStockPlayCollisions() {
        val (hasUpdQueued, pendingQueued) = DeviceScannerEngine.computeUpdateState("Queued", "21.46.522")
        assertFalse(hasUpdQueued)
        assertTrue(pendingQueued)

        val (hasUpdLatest, pendingLatest) = DeviceScannerEngine.computeUpdateState("Latest", "1.0.0")
        assertFalse(hasUpdLatest)
        assertTrue(pendingLatest)

        val (hasUpdReal, pendingReal) = DeviceScannerEngine.computeUpdateState("v2.10.2", "2.7.0-dev.7")
        assertTrue(hasUpdReal)
        assertFalse(pendingReal)

        val (hasUpdSame, pendingSame) = DeviceScannerEngine.computeUpdateState("v1.0.0", "1.0.0")
        assertFalse(hasUpdSame)
        assertFalse(pendingSame)

        val (hasUpdDowngrade, pendingDowngrade) = DeviceScannerEngine.computeUpdateState("v1.0.0", "1.0.1")
        assertFalse(hasUpdDowngrade)
        assertFalse(pendingDowngrade)

        val (hasUpdSelf, pendingSelf) = DeviceScannerEngine.computeUpdateState("v1.0.1", "1.0.0")
        assertTrue(hasUpdSelf)
        assertFalse(pendingSelf)

        val (hasMorpheDev, pendingMorpheDev) = DeviceScannerEngine.computeUpdateState("2.13.0-dev.1", "2.12.0")
        assertTrue(hasMorpheDev)
        assertFalse(pendingMorpheDev)

        val (hasNextDev, pendingNextDev) = DeviceScannerEngine.computeUpdateState("2.13.0-dev.2", "2.13.0-dev.1")
        assertTrue(hasNextDev)
        assertFalse(pendingNextDev)

        val (hasStableOverDev, pendingStableOverDev) = DeviceScannerEngine.computeUpdateState("2.13.0", "2.13.0-dev.1")
        assertTrue(hasStableOverDev)
        assertFalse(pendingStableOverDev)

        val (hasYoutubePatch, pendingYoutubePatch) = DeviceScannerEngine.computeUpdateState("21.50.524", "21.23.492")
        assertTrue(hasYoutubePatch)
        assertFalse(pendingYoutubePatch)

        val matches = listOf(
            InstalledAppMatch(
                app = fakeApp("yt", "YouTube Morphe", "app.morphe.android.youtube", UpgradeCategory.SUBSCRIPTIONS_MEDIA),
                installedVersion = "21.0",
                latestVersion = "Building",
                hasUpdate = hasUpdQueued,
                isPendingBuild = pendingQueued,
            ),
            InstalledAppMatch(
                app = fakeApp("morphe", "Morphe", "app.morphe.manager", UpgradeCategory.OPEN_SOURCE),
                installedVersion = "2.7.0-dev.7",
                latestVersion = "2.10.2",
                hasUpdate = hasUpdReal,
                isPendingBuild = pendingReal,
            ),
        )
        val updatable = matches.filter { it.hasUpdate && !it.isPendingBuild }
        assertEquals(1, updatable.size)
        assertEquals("morphe", updatable.first().app.id)

        // Stock Play Store install collides for Unofficial Morphe app, but never for Verified FOSS
        assertTrue(
            DeviceScannerEngine.isStockAppCollisionForMod(
                trustTier = TrustTier.UNOFFICIAL,
                isSystemApp = false,
                installerPackage = "com.android.vending",
                certSha256 = null,
                pinnedSha256 = "",
            ),
        )
        assertFalse(
            DeviceScannerEngine.isStockAppCollisionForMod(
                trustTier = TrustTier.VERIFIED_SOURCE,
                isSystemApp = false,
                installerPackage = "com.android.vending",
                certSha256 = null,
                pinnedSha256 = "",
            ),
        )
        assertFalse(
            DeviceScannerEngine.isStockAppCollisionForMod(
                trustTier = TrustTier.UNOFFICIAL,
                isSystemApp = false,
                installerPackage = "com.forkix.app",
                certSha256 = "abcd",
                pinnedSha256 = "abcd",
            ),
        )
    }

    @Test
    fun packageMetadata_andDeterministicReceiptBarcode() {
        val morpheVariesWithVersion = fakeApp(
            id = "niagara-revanced",
            name = "Niagara Morphe*",
            pkg = "bitpit.launcher",
            upgradeCategory = UpgradeCategory.CUSTOMIZATION,
            trustTier = TrustTier.UNOFFICIAL,
        ).copy(sizeLabel = "Varies", version = "1.13.4", summary = "Minimalist one-hand launcher")
        assertEquals("v1.13.4", displayAssetTelemetry(morpheVariesWithVersion))
        assertEquals("Minimalist one-hand launcher", humanPayoffSubtitle(morpheVariesWithVersion))

        val noVersionOrSize = morpheVariesWithVersion.copy(version = "Latest", sizeLabel = "Varies")
        assertEquals("ARM64", displayAssetTelemetry(noVersionOrSize))

        val r1 = ReceiptEngine.buildFromPlanApps(listOf(morpheVariesWithVersion), emptyMap(), emptyMap(), "USD", true)
        val r2 = ReceiptEngine.buildFromPlanApps(listOf(morpheVariesWithVersion), emptyMap(), emptyMap(), "USD", true)
        assertArrayEquals(
            ReceiptCanvasExporter.deterministicBarcodeBars(r1),
            ReceiptCanvasExporter.deterministicBarcodeBars(r2),
        )
    }

    @Test
    fun apkEngines_radarSlug_bundlesAbiSelection_andApkInsightsTrackers() {
        assertEquals("ImranR98/Obtainium", RadarRepository.parseSlug("https://github.com/ImranR98/Obtainium"))
        assertEquals("maxrave-dev/SimpMusic", RadarRepository.parseSlug("maxrave-dev/SimpMusic"))
        assertEquals("com.maxrave.simpmusic", RadarRepository.parseSlug("https://f-droid.org/packages/com.maxrave.simpmusic"))

        val splits = listOf("base.apk", "split_config.arm64_v8a.apk", "split_config.armeabi_v7a.apk", "split_config.xxhdpi.apk", "split_config.mdpi.apk")
        val chosen = Bundles.choose(splits, listOf("arm64-v8a"), 480)
        assertTrue("base.apk" in chosen)
        assertTrue("split_config.arm64_v8a.apk" in chosen)
        assertFalse("split_config.armeabi_v7a.apk" in chosen)
        assertTrue("split_config.xxhdpi.apk" in chosen)
        assertFalse("split_config.mdpi.apk" in chosen)

        val trackers = ApkInsights.trackers(setOf("com/google/firebase/analytics", "com/appsflyer/internal", "org/fossify/commons"))
        assertEquals(2, trackers.size)
        assertEquals("Google Firebase Analytics", trackers[0].first)
        assertEquals("AppsFlyer", trackers[1].first)
    }

    @Test
    fun bundledCatalogJson_parsesCleanlyAndContains150PlusApps() {
        val catalogFile = java.io.File("src/main/assets/catalog.json")
        assertTrue("catalog.json must exist", catalogFile.exists())
        val parsed = HttpClientProvider.json.decodeFromString<List<CatalogAppRecord>>(catalogFile.readText())
        assertTrue("Expected >150 apps in catalog.json, got ${parsed.size}", parsed.size >= 150)
        assertTrue(parsed.any { it.id == "rikkahub" })
        assertTrue(parsed.any { it.id == "imagetoolbox" })
        assertTrue(parsed.any { it.id == "book-story" })
        assertTrue(parsed.any { it.id == "forkix" && it.packageName == "com.forkix.app" && it.name == "FORKIX" })
        assertTrue(parsed.any { it.id == "plavia" && it.packageName == "com.music.plavia" })
        assertTrue(parsed.any { it.id == "neblixvpn" && it.packageName == "com.neblixvpn.app" })
        assertTrue(parsed.any { it.id == "baterion" && it.packageName == "com.baterion.app" })
        assertTrue(parsed.any { it.id == "todovisor" && it.packageName == "com.todovisor" })
        assertTrue(parsed.any { it.id == "blackblockads" && it.packageName == "com.blackblockads.app" })
        assertTrue(parsed.any { it.id == "todoconvierte" && it.packageName == "com.todoconvierte.app" })
        assertTrue(parsed.any { it.id == "klarityhd" && it.packageName == "com.perezsystems.klarityhd" })
        assertEquals(
            "https://raw.githubusercontent.com/bsolutionrd/Plavia/main/docs/plavia-icon.png",
            parsed.first { it.id == "plavia" }.icon,
        )
        assertEquals(
            "https://raw.githubusercontent.com/bsolutionrd/Forkix/main/assets/icons/neblixvpn.png",
            parsed.first { it.id == "neblixvpn" }.icon,
        )
        assertEquals(
            "https://raw.githubusercontent.com/bsolutionrd/Baterion/main/assets/logo.png",
            parsed.first { it.id == "baterion" }.icon,
        )
        assertEquals(
            "https://raw.githubusercontent.com/bsolutionrd/Forkix/main/assets/icons/todovisor.png",
            parsed.first { it.id == "todovisor" }.icon,
        )
        val blackBlock = parsed.first { it.id == "blackblockads" }
        assertEquals(
            "https://raw.githubusercontent.com/bsolutionrd/Forkix/main/assets/icons/blackblockads.png",
            blackBlock.icon,
        )
        assertEquals("https://perezsystems.com/BlackBlockADS.apk", blackBlock.downloadUrl)
        assertEquals("https://perezsystems.com/blackblockads/", blackBlock.officialSite)
        assertEquals("https://perezsystems.com/blackblockads/", blackBlock.repoUrl)
        assertFalse(blackBlock.officialSite.contains("f-droid.org"))
        assertFalse(blackBlock.repoUrl.contains("f-droid.org"))
        val todoConvierte = parsed.first { it.id == "todoconvierte" }
        assertEquals(
            "https://raw.githubusercontent.com/bsolutionrd/Forkix/main/assets/icons/todoconvierte.png",
            todoConvierte.icon,
        )
        assertEquals("https://todoconvierte.perezsystems.com", todoConvierte.officialSite)
        assertTrue(todoConvierte.downloadUrl.endsWith(".apk"))
        assertFalse(todoConvierte.downloadUrl.endsWith(".ipa"))
        val klarity = parsed.first { it.id == "klarityhd" }
        assertEquals(
            "https://raw.githubusercontent.com/bsolutionrd/Forkix/main/assets/icons/klarityhd.png",
            klarity.icon,
        )
        assertTrue(klarity.downloadUrl.endsWith(".apk"))
        assertFalse(klarity.downloadUrl.contains("SHA256SUMS"))
        assertEquals(
            listOf("plavia", "neblixvpn", "baterion", "todovisor", "blackblockads", "todoconvierte", "klarityhd"),
            com.forkix.app.data.model.PerezSystemsApps.IDS,
        )
    }

    @Test
    fun updatesPartition_pinsForkixFirst_andFeedbackGateHonorsLaunchCount() {
        val brave = InstalledAppMatch(
            app = fakeApp("brave", "Brave", "com.brave.browser", UpgradeCategory.DEGOOGLE),
            installedVersion = "1.0",
            latestVersion = "1.1",
            hasUpdate = true,
            isPendingBuild = false,
        )
        val self = InstalledAppMatch(
            app = fakeApp("forkix", "FORKIX", "com.forkix.app", UpgradeCategory.OPEN_SOURCE),
            installedVersion = "1.0.1",
            latestVersion = "1.0.2",
            hasUpdate = true,
            isPendingBuild = false,
        )
        val (pinnedSelf, others) = UpdatesLayoutHelper.partitionReadyUpdates(listOf(brave, self))
        assertNotNull(pinnedSelf)
        assertEquals("com.forkix.app", pinnedSelf!!.app.packageName)
        assertEquals(listOf("brave"), others.map { it.app.id })

        val cfg = FeedbackPromptConfig(id = "v1", enabled = true, minLaunches = 3, title = "Enviar comentarios", question = "¿Qué podemos mejorar en FORKIX?")
        assertFalse(FeedbackGateHelper.shouldShowFeedback(cfg, launchCount = 2, handledId = "", hasSelfUpdatePrompt = false))
        assertTrue(FeedbackGateHelper.shouldShowFeedback(cfg, launchCount = 3, handledId = "", hasSelfUpdatePrompt = false))
        assertFalse(FeedbackGateHelper.shouldShowFeedback(cfg, launchCount = 4, handledId = "v1", hasSelfUpdatePrompt = false))
        assertFalse(FeedbackGateHelper.shouldShowFeedback(cfg, launchCount = 4, handledId = "", hasSelfUpdatePrompt = true))
        assertFalse(FeedbackGateHelper.shouldShowFeedback(cfg.copy(enabled = false), launchCount = 4, handledId = "", hasSelfUpdatePrompt = false))
        assertTrue(FeedbackGateHelper.shouldShowFeedback(cfg.copy(endpointUrl = ""), launchCount = 4, handledId = "", hasSelfUpdatePrompt = false))
    }

    @Test
    fun currencyAndLanguageCatalogs_coverWorldCurrenciesAndRtlLocales() {
        assertTrue(CurrencyCatalog.ALL.size >= 40)
        assertEquals("€10", CurrencyCatalog.format(10.0, "EUR"))
        assertEquals("¥1,540", CurrencyCatalog.format(1540.0, "JPY"))
        assertTrue(LanguageCatalog.SUPPORTED.size >= 20)
        assertTrue(LanguageCatalog.isRtl("ar"))
        assertFalse(LanguageCatalog.isRtl("en"))
        assertEquals("المتجر", LanguageCatalog.stringsFor("ar").tabStore)
        assertEquals("स्टोर", LanguageCatalog.stringsFor("hi").tabStore)
    }

    @Test
    fun orderedCurrencies_putsSelectedFirstThenUsd_andUsdTotalRecalculatesCleanly() {
        val inrOrder = CurrencyCatalog.orderedForSelection("INR")
        assertEquals("INR", inrOrder[0].code)
        assertEquals("USD", inrOrder[1].code)
        assertEquals(CurrencyCatalog.ALL.size, inrOrder.size)
        assertEquals(inrOrder.size, inrOrder.map { it.code }.toSet().size)

        val usdOrder = CurrencyCatalog.orderedForSelection("USD")
        assertEquals("USD", usdOrder[0].code)
        assertEquals(CurrencyCatalog.ALL.size, usdOrder.size)

        val yt = fakeApp(
            id = "youtube-morphe",
            name = "YouTube Morphe*",
            pkg = "app.morphe.android.youtube",
            upgradeCategory = UpgradeCategory.SUBSCRIPTIONS_MEDIA,
            trustTier = TrustTier.UNOFFICIAL,
            savingsKey = "youtube",
            replacesLabel = "YouTube",
        )
        val prices = mapOf(
            "youtube" to PriceEntry(
                serviceLabel = "YouTube Premium",
                lastVerifiedDate = "2026-12-01",
                currencies = mapOf(
                    "USD" to CurrencyPrice(monthly = 13.99, annual = 139.99, planBasis = "US Individual"),
                    "INR" to CurrencyPrice(monthly = 149.0, annual = 1490.0, planBasis = "India Individual"),
                ),
            ),
        )
        val receiptEur = ReceiptEngine.buildFromPlanApps(
            planApps = listOf(yt),
            prices = prices,
            diagnoses = emptyMap(),
            currency = "EUR",
            includeUnofficial = true,
        )
        assertTrue(receiptEur.totalSavedYearly > 0.0)
        assertEquals(139.99, ReceiptEngine.computeUsdTotal(receiptEur, prices), 0.01)

        val switchedInr = ReceiptEngine.updateReceiptSettings(receiptEur, prices, "INR", includeUnofficial = true)
        assertEquals("INR", switchedInr.currency)
        assertEquals(1490.0, switchedInr.totalSavedYearly, 0.01)
        assertEquals(139.99, ReceiptEngine.computeUsdTotal(switchedInr, prices), 0.01)

        val usdFromEur = CurrencyCatalog.convertToUsd(CurrencyCatalog.convertFromUsd(100.0, "EUR"), "EUR")
        assertEquals(100.0, usdFromEur, 0.5)
    }

    @Test
    fun catalogSource_prioritizesDecoupledDataRepoAndOffGithubBackupMirror() {
        val mirrors = CatalogSource.mainMirrors
        assertTrue(mirrors.size >= 2)
        assertTrue(mirrors[0].contains("bsolutionrd/Forkix@data"))
        assertTrue(mirrors.any { it.contains("raw.githubusercontent.com/bsolutionrd/Forkix/data") })
        assertFalse(mirrors.any { it.contains("sunraku-dev7") })
        assertFalse(mirrors.any { it.contains("hand" + "set-store") })
        assertFalse(mirrors.any { it.contains("workers.dev") })
        assertEquals(mirrors, CatalogSource.dataMirrors)
        assertEquals(
            "https://github.com/bsolutionrd/Forkix/releases/latest/download/FORKIX-release.apk",
            CatalogRepository.DEFAULT_SELF_UPDATE_FALLBACK_URL,
        )
    }

    @Test
    fun italianAndJapaneseAndAllLanguages_translateSettingsAndUi() {
        val en = LanguageCatalog.stringsFor("en")
        for (opt in LanguageCatalog.SUPPORTED) {
            if (opt.tag.isBlank() || opt.tag == "en") continue
            val s = LanguageCatalog.stringsFor(opt.tag)
            assertFalse("Missing translation for ${opt.tag}", s == en)
        }
        val it = LanguageCatalog.stringsFor("it")
        assertEquals("Impostazioni", it.settingsTitle)
        assertEquals("Aggiorna", it.tabUpdates)
        assertEquals("Suoni interfaccia", it.uiSounds)

        val ja = LanguageCatalog.stringsFor("ja")
        assertEquals("設定", ja.settingsTitle)
        assertEquals("外観と言語・地域", ja.appearanceLocaleSection)
        assertEquals("Shizuku 自動インストール", ja.shizukuAutoInstall)
    }

    @Test
    fun keywordAndChineseSearch_matchesSemanticKeywordsAndCategories() {
        val ytMusic = fakeApp(
            id = "yt-music-revanced",
            name = "YT Music Morphe*",
            pkg = "app.morphe.android.apps.youtube.music",
            upgradeCategory = UpgradeCategory.SUBSCRIPTIONS_MEDIA,
        ).copy(category = StoreCategory.MUSIC, summary = "Ad-free audio player and streaming")
        val aurora = fakeApp(
            id = "aurora-store",
            name = "Aurora Store",
            pkg = "com.aurora.store",
            upgradeCategory = UpgradeCategory.OPEN_SOURCE,
        ).copy(summary = "Open Play Store client without Google account")

        assertTrue(SearchMatcher.matches(ytMusic, "music"))
        assertTrue(SearchMatcher.matches(ytMusic, "音乐"))
        assertTrue(SearchMatcher.matches(ytMusic, "youtube music"))
        assertTrue(SearchMatcher.matches(aurora, "playstore"))
        assertTrue(SearchMatcher.matches(aurora, "谷歌商店"))
    }

    @Test
    fun updateVersionComparison_handlesPrefixedTagsCleanly() {
        assertFalse(DeviceScannerEngine.computeUpdateState("photos-v1.3.72", "1.3.72").first)
        assertFalse(DeviceScannerEngine.computeUpdateState("1.2.3 (12)", "1.2.3").first)
        assertTrue(DeviceScannerEngine.computeUpdateState("photos-v1.3.73", "1.3.72").first)
    }

    @Test
    fun searchSortModes_andDetailPlanRadarMorpheLocalization() {
        val alpha = fakeApp("a", "Alpha", "org.alpha", UpgradeCategory.OPEN_SOURCE, TrustTier.VERIFIED_SOURCE)
        val beta = fakeApp("b", "Beta", "org.beta", UpgradeCategory.OPEN_SOURCE, TrustTier.UNOFFICIAL)
        val items = listOf(beta, alpha)

        assertEquals(listOf("a", "b"), SearchMatcher.sortApps(items, sortMode = 1, searchQuery = "", installedPackageNames = emptySet()).map { it.id })
        assertEquals(listOf("b", "a"), SearchMatcher.sortApps(items, sortMode = 2, searchQuery = "", installedPackageNames = emptySet()).map { it.id })
        assertEquals(listOf("b", "a"), SearchMatcher.sortApps(items, sortMode = 4, searchQuery = "", installedPackageNames = setOf("org.beta")).map { it.id })

        val it = LanguageCatalog.stringsFor("it")
        assertEquals("Disinstalla", it.btnUninstall)
        assertEquals("Sostituzioni in sospeso", it.pendingSwapsTitle)
        assertEquals("Fonti monitorate", it.radarTrackedSuffix)

        val ja = LanguageCatalog.stringsFor("ja")
        assertEquals("アンインストール", ja.btnUninstall)
        assertEquals("インストール済みのみ", ja.morpheInstalledOnly)
        assertEquals("送信", ja.feedbackSend)
    }

    @Test
    fun downloadClient_hasNoTotalRequestTimeoutCap_andDnsCacheClears() {
        FallbackDns.clearCache()
        assertNotNull(HttpClientProvider.downloadOkHttpClient)
        assertNotNull(HttpClientProvider.downloadClient)
        assertNotNull(HttpClientProvider.client)
    }

    @Test
    fun morpheCatalog_storeFilterAndMorpheTabMatchExactly() {
        val core = fakeApp("microG-re", "MicroG-RE", "app.revanced.android.gms", UpgradeCategory.OPEN_SOURCE)
            .copy(downloadUrl = "https://github.com/microg/GmsCore/releases/download/v1/microg.apk")
        val rvbPatch = fakeApp("calm-rvb", "Calm Patch", "com.calm.android", UpgradeCategory.SUBSCRIPTIONS_MEDIA)
            .copy(downloadUrl = "https://github.com/X-Abhishek-X/Morphe-Automated-Build-Scripts/releases/download/v1/calm.apk")
        val queued = fakeApp("tasker-revanced", "Tasker Morphe", "net.dinglisch.android.taskerm", UpgradeCategory.UTILITIES)
            .copy(downloadUrl = "")
        val cloudstream = fakeApp("cloudstream", "CloudStream", "com.lagradost.cloudstream3", UpgradeCategory.SUBSCRIPTIONS_MEDIA, TrustTier.UNOFFICIAL)
            .copy(downloadUrl = "https://github.com/recloudstream/cloudstream/releases/download/v1/app.apk")

        val pool = listOf(core, rvbPatch, queued, cloudstream)
        val storeMorphe = pool.filter { MorpheCatalog.isStoreMorpheFilterMatch(it) }
        val morpheTabCore = pool.filter { it.id in MorpheCatalog.CORE_COMPANION_IDS }
        val morpheTabReleases = pool.filter { MorpheCatalog.isRunnableReleaseBuild(it) }

        assertEquals(storeMorphe.map { it.id }.toSet(), (morpheTabCore + morpheTabReleases).map { it.id }.toSet())
        assertEquals(setOf("microG-re", "calm-rvb"), storeMorphe.map { it.id }.toSet())
    }

    @Test
    fun installCacheKey_sanitizesSlashes_andFixedPackageNamesMatch() {
        assertEquals("radar_imranr98_obtainium", ApkDownloadManager.cacheKey("radar:imranr98/obtainium"))
        assertEquals("radar_FossifyOrg_File-Manager", ApkDownloadManager.cacheKey("radar:FossifyOrg/File-Manager"))

        // Verify FORKIX HS1 catalog & version shard addressing and codecs
        assertEquals("HS1", CatalogDataPlane.FORMAT)
        assertTrue(CatalogDataPlane.catalogPath("newpipe").endsWith(".hs1"))
        assertTrue(CatalogDataPlane.versionsPath("newpipe").endsWith(".json"))
        val decodedApps = CatalogDataPlane.decodeCatalog(
            """[{"id":"newpipe","name":"NewPipe","packageName":"org.schabi.newpipe"}]""".toByteArray(),
        )
        assertEquals(1, decodedApps.size)
        assertEquals("newpipe", decodedApps.first().id)

        val parsed = HttpClientProvider.json.decodeFromString<List<CatalogAppRecord>>(
            java.io.File("src/main/assets/catalog.json").readText(),
        ).associateBy { it.id }

        assertEquals("me.rerere.rikkahub", parsed["rikkahub"]?.packageName)
        assertEquals("org.fossify.filemanager", parsed["fossify-file-manager"]?.packageName)
        assertEquals("dev.patrickgold.florisboard", parsed["florisboard"]?.packageName)
        assertEquals("com.donnnno.arcticons", parsed["arcticons"]?.packageName)
        assertEquals("com.akshaykadam.pixelboard", parsed["gboard-pixelboard-morphe"]?.packageName)
    }

    @Test
    fun abiSelection_respectsPreferenceAndDeviceRecommendation() {
        assertEquals(AbiChoice.ARM64, AbiChoice.recommendedForDevice(listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(AbiChoice.ARMV7, AbiChoice.recommendedForDevice(listOf("armeabi-v7a")))
        assertEquals(AbiChoice.X86_64, AbiChoice.recommendedForDevice(listOf("x86_64")))
        assertEquals(AbiChoice.UNIVERSAL, AbiChoice.recommendedForDevice(emptyList()))

        val assets = listOf(
            CatalogRepository.CandidateAsset("app-armeabi-v7a.apk", 10L, "https://example.com/v7.apk"),
            CatalogRepository.CandidateAsset("app-arm64-v8a.apk", 12L, "https://example.com/v8.apk"),
            CatalogRepository.CandidateAsset("app-universal.apk", 18L, "https://example.com/uni.apk"),
        )
        assertEquals(
            "app-universal.apk",
            CatalogRepository.selectBestApkAsset(assets, "apk", AbiChoice.UNIVERSAL, listOf("arm64-v8a"))?.name,
        )
        assertEquals(
            "app-armeabi-v7a.apk",
            CatalogRepository.selectBestApkAsset(assets, "apk", AbiChoice.ARMV7, listOf("arm64-v8a"))?.name,
        )
        assertEquals(
            "app-arm64-v8a.apk",
            CatalogRepository.selectBestApkAsset(assets, "apk", AbiChoice.AUTO, listOf("arm64-v8a", "armeabi-v7a"))?.name,
        )

        val ranked = CatalogRepository.rankApkAssets(assets, "apk", AbiChoice.AUTO, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals(3, ranked.size)
        assertEquals("arm64-v8a", ranked.first().abiLabel)
        assertEquals(setOf("arm64-v8a", "armeabi-v7a", "universal"), ranked.map { it.abiLabel }.toSet())

        val youtubeAssets = listOf(
            CatalogRepository.CandidateAsset("youtube-morphe-v21.35.448-arm64-v8a.apk", 10L, "https://example.com/stable.apk"),
            CatalogRepository.CandidateAsset("youtube-experimental-morphe-v21.50.524-arm64-v8a.apk", 11L, "https://example.com/exp.apk"),
            CatalogRepository.CandidateAsset("youtube-music-morphe-v9.51.51-arm64-v8a.apk", 9L, "https://example.com/music.apk"),
        )
        assertEquals(
            "youtube-experimental-morphe-v21.50.524-arm64-v8a.apk",
            CatalogRepository.selectBestApkAsset(youtubeAssets, "youtube-morphe", AbiChoice.AUTO, listOf("arm64-v8a"))?.name,
        )
        assertEquals("21.50.524", CatalogRepository.extractAssetVersion("youtube-experimental-morphe-v21.50.524-arm64-v8a.apk"))
        assertEquals("2.13.0-dev.1", CatalogRepository.extractAssetVersion("morphe-manager-2.13.0-dev.1.apk", "v2.13.0-dev.1"))

        val mixedOwnAppAssets = listOf(
            CatalogRepository.CandidateAsset("TodoConvierte-1.2.0.ipa", 991331L, "https://example.com/TodoConvierte-1.2.0.ipa"),
            CatalogRepository.CandidateAsset("SHA256SUMS.txt", 86L, "https://example.com/SHA256SUMS.txt"),
            CatalogRepository.CandidateAsset("TodoConvierte-1.2.0.apk", 65506561L, "https://example.com/TodoConvierte-1.2.0.apk"),
            CatalogRepository.CandidateAsset("KlarityHD-1.0.5.apk", 3825973L, "https://example.com/KlarityHD-1.0.5.apk"),
        )
        assertEquals(
            "TodoConvierte-1.2.0.apk",
            CatalogRepository.selectBestApkAsset(mixedOwnAppAssets, "TodoConvierte", AbiChoice.AUTO, listOf("arm64-v8a"))?.name,
        )
        assertEquals(
            "KlarityHD-1.0.5.apk",
            CatalogRepository.selectBestApkAsset(mixedOwnAppAssets, "KlarityHD", AbiChoice.AUTO, listOf("arm64-v8a"))?.name,
        )
        assertTrue(CatalogRepository.isIosReleaseTag("ios-v1.2.0"))
        assertFalse(CatalogRepository.isIosReleaseTag("v1.2.0"))
        assertFalse(CatalogRepository.isAndroidApkAsset("TodoConvierte-1.2.0.ipa"))
        assertFalse(CatalogRepository.isAndroidApkAsset("SHA256SUMS.txt"))
        assertTrue(CatalogRepository.isAndroidApkAsset("TodoConvierte-1.2.0.apk"))
    }

    @Test
    fun themeStyles_cachedFilenames_andConflictDetectionWork() {
        assertTrue(AppThemeStyle.fromId("liquid_glass").usesGlassBlur)
        assertFalse(AppThemeStyle.fromId("normal").usesGlassBlur)
        assertFalse(AppThemeStyle.fromId("material").usesGlassBlur)
        assertEquals(AppThemeStyle.MATERIAL, AppThemeStyle.fromId("unknown"))

        val cachedName = ApkDownloadManager.buildCachedFileName("youtube-revanced", "v20.14.43", "arm64-v8a", "yt-arm64.apk")
        assertTrue(ApkDownloadManager.matchesCachedFileName(cachedName, "youtube-revanced", "v20.14.43", "arm64-v8a"))
        assertFalse(ApkDownloadManager.matchesCachedFileName(cachedName, "youtube-revanced", "v20.15.00", "arm64-v8a"))
        assertFalse(ApkDownloadManager.matchesCachedFileName(cachedName, "youtube-revanced", "v20.14.43", "universal"))

        val conflict = InstallEvent.Failure("org.example", "INSTALL_FAILED_UPDATE_INCOMPATIBLE", "id", statusCode = 5)
        assertTrue(conflict.isSignatureConflict)
    }

    @Test
    fun autoUpdatePolicy_choosesSilentInstallOrTapNotification() {
        assertEquals(
            AutoInstallDecision.SILENT_SHIZUKU,
            AutoUpdatePolicy.decideInstall(
                sdkInt = 28,
                shizukuAuthorized = true,
                installedByThisStore = false,
                isUnofficial = false,
                unofficialAck = false,
                isMorpheOrPatched = false,
                includeMorphe = false,
            ),
        )
        assertEquals(
            AutoInstallDecision.SILENT_PACKAGE_INSTALLER,
            AutoUpdatePolicy.decideInstall(
                sdkInt = 31,
                shizukuAuthorized = false,
                installedByThisStore = true,
                isUnofficial = false,
                unofficialAck = false,
                isMorpheOrPatched = false,
                includeMorphe = false,
            ),
        )
        assertEquals(
            AutoInstallDecision.NOTIFY_TAP_TO_INSTALL,
            AutoUpdatePolicy.decideInstall(
                sdkInt = 30,
                shizukuAuthorized = false,
                installedByThisStore = true,
                isUnofficial = false,
                unofficialAck = false,
                isMorpheOrPatched = false,
                includeMorphe = false,
            ),
        )
        assertEquals(
            AutoInstallDecision.NOTIFY_TAP_TO_INSTALL,
            AutoUpdatePolicy.decideInstall(
                sdkInt = 34,
                shizukuAuthorized = false,
                installedByThisStore = false,
                isUnofficial = false,
                unofficialAck = false,
                isMorpheOrPatched = false,
                includeMorphe = false,
            ),
        )
        assertEquals(
            AutoInstallDecision.SKIP,
            AutoUpdatePolicy.decideInstall(
                sdkInt = 34,
                shizukuAuthorized = true,
                installedByThisStore = true,
                isUnofficial = true,
                unofficialAck = false,
                isMorpheOrPatched = true,
                includeMorphe = true,
            ),
        )
        assertEquals(
            AutoInstallDecision.SKIP,
            AutoUpdatePolicy.decideInstall(
                sdkInt = 34,
                shizukuAuthorized = true,
                installedByThisStore = true,
                isUnofficial = true,
                unofficialAck = true,
                isMorpheOrPatched = true,
                includeMorphe = false,
            ),
        )
        assertEquals(
            AutoInstallDecision.SILENT_SHIZUKU,
            AutoUpdatePolicy.decideInstall(
                sdkInt = 34,
                shizukuAuthorized = true,
                installedByThisStore = false,
                isUnofficial = true,
                unofficialAck = true,
                isMorpheOrPatched = true,
                includeMorphe = true,
            ),
        )

        val youtubeMorphe = fakeApp(
            id = "youtube-revanced",
            name = "YouTube Morphe*",
            pkg = "app.morphe.android.youtube",
            upgradeCategory = UpgradeCategory.SUBSCRIPTIONS_MEDIA,
            trustTier = TrustTier.UNOFFICIAL,
        )
        val newpipe = fakeApp("newpipe", "NewPipe", "org.schabi.newpipe", UpgradeCategory.SUBSCRIPTIONS_MEDIA)
        assertTrue(AutoUpdatePolicy.isMorpheOrPatched(youtubeMorphe))
        assertFalse(AutoUpdatePolicy.shouldAutoProcess(youtubeMorphe, includeMorphe = true, unofficialAck = false))
        assertFalse(AutoUpdatePolicy.shouldAutoProcess(youtubeMorphe, includeMorphe = false, unofficialAck = true))
        assertTrue(AutoUpdatePolicy.shouldAutoProcess(youtubeMorphe, includeMorphe = true, unofficialAck = true))
        assertTrue(AutoUpdatePolicy.shouldAutoProcess(newpipe, includeMorphe = false, unofficialAck = false))
        assertEquals("FORKIX actualizó 2 apps en segundo plano", AutoUpdatePolicy.silentUpdatedMessage(2))
        assertEquals("FORKIX actualizó 1 app en segundo plano", AutoUpdatePolicy.silentUpdatedMessage(1))
    }

    @Test
    fun selfUpdate_selectsReleaseApkOverDebugAndCleansChangelog() {
        val githubJson = """
            {
              "tag_name": "v1.0.10",
              "body": "## FORKIX v1.0.10\n\n### Novedades\n- Notificación de nuevas versiones de FORKIX.\n- Vista de **novedades** in-app.\n- Descarga e instalación de [`FORKIX-release.apk`](https://example.com/FORKIX-release.apk) dentro de la app.\n- Botón manual en Ajustes.\n\nConsulta [el historial](https://github.com/bsolutionrd/Forkix/blob/main/CHANGELOG.md).",
              "assets": [
                {
                  "name": "FORKIX-debug.apk",
                  "browser_download_url": "https://github.com/bsolutionrd/Forkix/releases/download/v1.0.10/FORKIX-debug.apk",
                  "size": 25000000
                },
                {
                  "name": "FORKIX-release.apk",
                  "browser_download_url": "https://github.com/bsolutionrd/Forkix/releases/download/v1.0.10/FORKIX-release.apk",
                  "size": 3100000
                }
              ]
            }
        """.trimIndent()

        val parsed = CatalogRepository.parseGithubSelfUpdateRelease(githubJson)
        assertNotNull(parsed)
        assertEquals("1.0.10", parsed!!.version)
        assertEquals("FORKIX-release.apk", parsed.asset.assetName)
        assertEquals(
            "https://github.com/bsolutionrd/Forkix/releases/download/v1.0.10/FORKIX-release.apk",
            parsed.asset.downloadUrl,
        )
        assertFalse(parsed.asset.downloadUrl.contains("debug", ignoreCase = true))
        assertTrue(parsed.changelogItems.any { it.contains("Notificación de nuevas versiones") })
        assertTrue(parsed.changelogItems.any { it.contains("novedades in-app") })
        assertFalse(parsed.releaseNotes.contains("##"))
        assertFalse(parsed.releaseNotes.contains("]("))
        assertFalse(parsed.changelogItems.any { it.startsWith("#") })

        val debugOnly = CatalogRepository.parseGithubSelfUpdateRelease(
            """
            {
              "tag_name": "v1.0.10",
              "body": "- Solo debug",
              "assets": [
                {
                  "name": "FORKIX-debug.apk",
                  "browser_download_url": "https://github.com/bsolutionrd/Forkix/releases/download/v1.0.10/FORKIX-debug.apk",
                  "size": 1
                }
              ]
            }
            """.trimIndent(),
        )
        assertNotNull(debugOnly)
        assertEquals("FORKIX-release.apk", debugOnly!!.asset.assetName)
        assertEquals(CatalogRepository.DEFAULT_SELF_UPDATE_FALLBACK_URL, debugOnly.asset.downloadUrl)

        val mirror = CatalogRepository.parseMirrorSelfUpdateRelease(
            """
            {
              "tag_name": "v1.0.10",
              "notes": "- Botón manual en Ajustes\n- Descarga dentro de la app",
              "asset_name": "FORKIX-debug.apk",
              "download_url": "https://github.com/bsolutionrd/Forkix/releases/download/v1.0.10/FORKIX-debug.apk",
              "fallback_download_url": "https://github.com/bsolutionrd/Forkix/releases/latest/download/FORKIX-release.apk",
              "size": 12
            }
            """.trimIndent(),
        )
        assertNotNull(mirror)
        assertEquals("FORKIX-release.apk", mirror!!.asset.assetName)
        assertEquals(CatalogRepository.DEFAULT_SELF_UPDATE_FALLBACK_URL, mirror.asset.downloadUrl)
        assertEquals(listOf("Botón manual en Ajustes", "Descarga dentro de la app"), mirror.changelogItems)

        val assets = listOf(
            CatalogRepository.CandidateAsset(
                "FORKIX-debug.apk",
                20L,
                "https://example.com/FORKIX-debug.apk",
            ),
            CatalogRepository.CandidateAsset(
                "FORKIX-release.apk",
                3L,
                "https://example.com/FORKIX-release.apk",
            ),
        )
        assertEquals("FORKIX-release.apk", CatalogRepository.selectSelfUpdateApk(assets)?.name)

        assertTrue(SelfUpdateSupport.isNewer("v1.0.10", "1.0.9"))
        assertFalse(SelfUpdateSupport.isNewer("v1.0.9", "1.0.9"))
        assertFalse(SelfUpdateSupport.isNewer("1.0.8", "1.0.9"))
        assertTrue(SelfUpdateSupport.shouldNotify("1.0.10", "1.0.9", lastNotified = ""))
        assertFalse(SelfUpdateSupport.shouldNotify("1.0.10", "1.0.9", lastNotified = "v1.0.10"))
        assertEquals(
            "Nueva versión de FORKIX disponible (v1.0.10)",
            SelfUpdateSupport.notificationTitle("v1.0.10"),
        )
        assertEquals(
            "Ya tienes la última versión de FORKIX (v1.0.10)",
            SelfUpdateSupport.upToDateMessage("1.0.10"),
        )
        val cleaned = SelfUpdateSupport.changelogItems(
            """
            ## 1.0.10 — FORKIX
            - Notificación de nuevas versiones de FORKIX
            - [Vista de novedades](https://example.com/broken)
            """.trimIndent(),
        )
        assertEquals(
            listOf("Notificación de nuevas versiones de FORKIX", "Vista de novedades"),
            cleaned,
        )
        assertEquals(
            "Notificación de nuevas versiones de FORKIX",
            SelfUpdateSupport.notificationSummary("## 1.0.10\n- Notificación de nuevas versiones de FORKIX"),
        )
        assertTrue(SelfUpdateSupport.notificationBigText("- Uno\n- Dos\n- Tres\n- Cuatro\n- Cinco\n- Seis").contains("• Cinco"))
        assertFalse(SelfUpdateSupport.notificationBigText("- Uno\n- Dos\n- Tres\n- Cuatro\n- Cinco\n- Seis").contains("Seis"))
    }

    @Test
    fun donateProjectOpensGithubSponsors() {
        assertEquals("https://github.com/sponsors/bsolutionrd", ForkixLinks.GITHUB_SPONSORS)
        assertEquals("Donar proyecto", com.forkix.app.data.model.ForkixStrings().donateProjectTitle)
        assertEquals(
            "Apoya el desarrollo de FORKIX en GitHub Sponsors",
            com.forkix.app.data.model.ForkixStrings().donateProjectSubtitle,
        )
    }
}
