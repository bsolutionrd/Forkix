package com.forkix.app

import com.forkix.app.data.backup.ForkixBackup
import com.forkix.app.data.fdroid.FdroidIndexParser
import com.forkix.app.data.model.ForkixAppItem
import com.forkix.app.data.model.StoreCategory
import com.forkix.app.data.model.TrustTier
import com.forkix.app.data.model.UpgradeCategory
import com.forkix.app.data.model.EffortLevel
import com.forkix.app.data.share.ShareLinks
import com.forkix.app.engine.ApkCacheCleaner
import com.forkix.app.engine.ApkIntegrity
import com.forkix.app.engine.InstalledAppMatch
import com.forkix.app.engine.PermissionDiff
import com.forkix.app.engine.PrivacyScore
import com.forkix.app.engine.UpdateIgnorePolicy
import com.forkix.app.engine.WhatsNewPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Forkix110UnitTest {

    @Test
    fun privacyScore_gradesFromTrackersAndSensitivePermissions() {
        val clean = PrivacyScore.evaluate(0, emptyList())
        assertEquals(PrivacyScore.Grade.A, clean.grade)

        val noisy = PrivacyScore.evaluate(
            trackerCount = 6,
            permissions = listOf(
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.CAMERA",
                "android.permission.READ_SMS",
                "android.permission.RECORD_AUDIO",
            ),
        )
        assertTrue(noisy.grade == PrivacyScore.Grade.E || noisy.grade == PrivacyScore.Grade.F)
        assertTrue(PrivacyScore.explanation(noisy).contains("Privacidad"))
    }

    @Test
    fun permissionDiff_detectsNewSensitivePermissions() {
        val diff = PermissionDiff.compare(
            installedPermissions = listOf("android.permission.INTERNET"),
            incomingPermissions = listOf(
                "android.permission.INTERNET",
                "android.permission.CAMERA",
                "android.permission.VIBRATE",
            ),
        )
        assertTrue(diff.hasNewSensitive)
        assertEquals(listOf("android.permission.CAMERA"), diff.newSensitive)
        assertTrue(diff.added.contains("android.permission.VIBRATE"))
    }

    @Test
    fun updateIgnorePolicy_freezesOrSkipsVersion() {
        val frozen = mapOf(
            "org.schabi.newpipe" to UpdateIgnorePolicy.Rule("org.schabi.newpipe", frozen = true),
        )
        assertTrue(UpdateIgnorePolicy.shouldHideUpdate("org.schabi.newpipe", "1.2.3", frozen))

        val skipped = mapOf(
            "org.schabi.newpipe" to UpdateIgnorePolicy.Rule(
                "org.schabi.newpipe",
                skippedVersion = "v1.2.3",
            ),
        )
        assertTrue(UpdateIgnorePolicy.shouldHideUpdate("org.schabi.newpipe", "1.2.3", skipped))
        assertFalse(UpdateIgnorePolicy.shouldHideUpdate("org.schabi.newpipe", "1.2.4", skipped))

        val match = InstalledAppMatch(
            app = fakeApp(),
            installedVersion = "1.0.0",
            latestVersion = "1.2.3",
            hasUpdate = true,
        )
        val filtered = UpdateIgnorePolicy.filterMatches(listOf(match), skipped)
        assertFalse(filtered.first().hasUpdate)
    }

    @Test
    fun apkIntegrity_verifiesHashAndInstalledSignature() {
        val file = File.createTempFile("forkix", ".apk")
        file.writeText("contenido-de-prueba")
        val actual = ApkIntegrity.sha256Hex(file)
        val ok = ApkIntegrity.verifyHash(file, actual)
        assertTrue(ok.matched)
        assertFalse(ok.skipped)
        val bad = ApkIntegrity.verifyHash(file, "00".repeat(32))
        assertFalse(bad.matched)
        val skipped = ApkIntegrity.verifyHash(file, "")
        assertTrue(skipped.skipped)

        val sums = "$actual  app-release.apk\n"
        assertEquals(actual, ApkIntegrity.hashFromSumsFile(sums, "app-release.apk"))

        val mismatch = ApkIntegrity.verifyInstalledSignature("aa", "bb")
        assertTrue(mismatch.blocked)
        val match = ApkIntegrity.verifyInstalledSignature("AA:BB", "aabb")
        assertTrue(match.matched)
        file.delete()
    }

    @Test
    fun fdroidParser_readsIndexV1AndV2() {
        val v1 = """
            {
              "repo": {"name": "IzzyOnDroid", "fingerprint": "AABB"},
              "apps": [{"packageName": "org.example.app", "name": "Ejemplo", "summary": "Demo", "icon": "org.example.app.png"}],
              "packages": {
                "org.example.app": [
                  {"versionName": "1.0.0", "versionCode": 1, "apkName": "org.example.app_1.apk", "hash": "abc", "size": 10},
                  {"versionName": "1.2.0", "versionCode": 3, "apkName": "org.example.app_3.apk", "hash": "def", "size": 20}
                ]
              }
            }
        """.trimIndent()
        val parsedV1 = FdroidIndexParser.parse(v1, "https://apt.izzysoft.de/fdroid/repo", "IzzyOnDroid")
        assertEquals("v1", parsedV1.format)
        assertEquals("1.2.0", parsedV1.apps.single().versionName)
        assertEquals("https://apt.izzysoft.de/fdroid/repo/org.example.app_3.apk", parsedV1.apps.single().downloadUrl)
        assertTrue(FdroidIndexParser.fingerprintMatches("aa:bb", "AABB"))

        val v2 = """
            {
              "repo": {"name": {"en-US": "Repo V2"}, "fingerprint": "CCDD"},
              "packages": {
                "org.example.v2": {
                  "metadata": {"name": {"es-ES": "App V2"}, "summary": {"es-ES": "Hola"}},
                  "versions": {
                    "h1": {
                      "file": {"name": "/org.example.v2_9.apk", "sha256": "ffff", "size": 44},
                      "manifest": {"versionName": "9.0", "versionCode": 9}
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val parsedV2 = FdroidIndexParser.parse(v2, "https://example.org/fdroid/repo", "Repo V2")
        assertEquals("v2", parsedV2.format)
        assertEquals("App V2", parsedV2.apps.single().name)
        assertEquals("9.0", parsedV2.apps.single().versionName)
    }

    @Test
    fun backup_roundTripKeepsAppsAndSettings() {
        val payload = ForkixBackup.Payload(
            exportedAt = 1L,
            installedApps = listOf(
                ForkixBackup.InstalledApp("newpipe", "org.schabi.newpipe", "NewPipe", "0.27.0"),
            ),
            bookmarks = listOf("newpipe"),
            wishlist = listOf("bitwarden"),
            planAppIds = listOf("newpipe"),
            completedAppIds = emptyList(),
            settings = ForkixBackup.Settings(languageTag = "es", autoUpdatesWifiOnly = true),
        )
        val encoded = ForkixBackup.encode(payload)
        val decoded = ForkixBackup.decode(encoded)
        assertEquals("newpipe", decoded.installedApps.single().appId)
        assertEquals("es", decoded.settings.languageTag)
        assertTrue(ForkixBackup.isValid(encoded))
        assertFalse(ForkixBackup.isValid("{no}"))
    }

    @Test
    fun shareLinks_andWhatsNew_andCacheCleaner() {
        assertEquals("forkix://app/newpipe", ShareLinks.appDeepLink("newpipe"))
        assertEquals("newpipe", ShareLinks.parseAppId("forkix://app/newpipe"))
        assertEquals(listOf("a", "b"), ShareLinks.parseListIds("forkix://list?ids=a,b"))
        assertTrue(WhatsNewPolicy.shouldShow("1.1.0", "1.0.15"))
        assertFalse(WhatsNewPolicy.shouldShow("1.1.0", "1.1.0"))

        val dir = File.createTempFile("forkix-cache", "").apply { delete(); mkdirs() }
        val old = File(dir, "newpipe__v_1__abi_auto__app.apk").apply { writeText("old"); setLastModified(1L) }
        val newer = File(dir, "newpipe__v_2__abi_auto__app.apk").apply { writeText("new"); setLastModified(System.currentTimeMillis()) }
        val stale = ApkCacheCleaner.collectDeletable(listOf(old, newer), System.currentTimeMillis(), 1000L)
        assertTrue(stale.contains(old))
        dir.deleteRecursively()
    }

    private fun fakeApp() = ForkixAppItem(
        id = "newpipe",
        name = "NewPipe",
        packageName = "org.schabi.newpipe",
        author = "Team",
        summary = "Video",
        iconUrl = "",
        category = StoreCategory.MEDIA,
        upgradeCategory = UpgradeCategory.SUBSCRIPTIONS_MEDIA,
        version = "1.2.3",
        sizeLabel = "10 MB",
        repoSlug = "TeamNewPipe/NewPipe",
        downloadUrl = "https://example.org/app.apk",
        releaseKeyword = "apk",
        screenshots = emptyList(),
        replaces = emptyList(),
        replacesLabel = "",
        effort = EffortLevel.TWO_MIN_SWAP,
        tradeoffGain = "",
        tradeoffLoss = "",
        trustTier = TrustTier.VERIFIED_SOURCE,
        signingFingerprint = "",
        savingsKey = null,
        shortCode = "np",
        license = "GPL",
        permissionsNote = "",
    )
}
