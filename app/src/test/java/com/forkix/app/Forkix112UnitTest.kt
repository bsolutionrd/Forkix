package com.forkix.app

import com.forkix.app.data.repo.CatalogRepository
import com.forkix.app.engine.ApkHttpDownloader
import com.forkix.app.engine.DeviceScannerEngine
import com.forkix.app.engine.VersionLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Forkix112UnitTest {

    @Test
    fun versionCompare_understandsDevSuffixAndMicroGUpdate() {
        val (microg, pending) = DeviceScannerEngine.computeUpdateState(
            latestVersion = "8.0.2-dev.11",
            installedVersion = "7.6.3-dev.6",
        )
        assertTrue(microg)
        assertFalse(pending)

        val (nextDev, _) = DeviceScannerEngine.computeUpdateState("8.0.2-dev.12", "8.0.2-dev.11")
        assertTrue(nextDev)

        val (sameDev, _) = DeviceScannerEngine.computeUpdateState("8.0.2-dev.11", "8.0.2-dev.11")
        assertFalse(sameDev)
    }

    @Test
    fun versionCompare_prefersVersionCodeAndIgnoresOlderCatalogName() {
        val (newerCode, _) = DeviceScannerEngine.computeUpdateState(
            latestVersion = "1.0.5",
            installedVersion = "1.0.7",
            latestVersionCode = 8,
            installedVersionCode = 7,
        )
        assertTrue(newerCode)

        val (olderName, _) = DeviceScannerEngine.computeUpdateState(
            latestVersion = "1.0.5",
            installedVersion = "1.0.7",
        )
        assertFalse(olderName)

        val (baterionOlder, _) = DeviceScannerEngine.computeUpdateState("2.7.6", "2.8.1")
        assertFalse(baterionOlder)
    }

    @Test
    fun versionCompare_doesNotTreatReleaseTagAsInstagramUpdate() {
        val (bogus, _) = DeviceScannerEngine.computeUpdateState(
            latestVersion = "260874",
            installedVersion = "460.0.0.45.74",
        )
        assertFalse(bogus)
    }

    @Test
    fun versionLabels_neverDrawBackwardArrow() {
        assertEquals("1.0.7", VersionLabels.displayLine("1.0.7", "1.0.7", hasUpdate = false))
        assertEquals(
            "Instalada 1.0.7 · catálogo 1.0.5",
            VersionLabels.displayLine("1.0.7", "1.0.5", hasUpdate = false),
        )
        assertEquals(
            "2.8.1 → 2.8.2",
            VersionLabels.displayLine("2.8.1", "2.8.2", hasUpdate = true),
        )
        assertEquals(
            "460.0.0.45.74",
            VersionLabels.displayLine("460.0.0.45.74", "260874", hasUpdate = false),
        )
        assertFalse(VersionLabels.displayLine("1.0.7", "1.0.5", hasUpdate = false).contains("→"))
    }

    @Test
    fun downloadRanges_splitFileWithoutGapsOrOverlap() {
        val ranges = ApkHttpDownloader.splitRanges(10_000_003L, 4)
        assertEquals(4, ranges.size)
        assertEquals(0L, ranges.first().first)
        assertEquals(10_000_002L, ranges.last().last)
        var expectedStart = 0L
        var covered = 0L
        ranges.forEach { range ->
            assertEquals(expectedStart, range.first)
            assertTrue(range.last >= range.first)
            covered += (range.last - range.first + 1)
            expectedStart = range.last + 1
        }
        assertEquals(10_000_003L, covered)
        assertEquals(1, ApkHttpDownloader.splitRanges(100L, 1).size)
    }

    @Test
    fun morpheVersionParsing_readsPikoCloneAndYoutubeAssetNames() {
        assertEquals(
            "458.0.0.58.163",
            CatalogRepository.extractAssetVersion("instagram-piko-clone-v458.0.0.58.163-arm64-v8a.apk"),
        )
        assertEquals(
            "21.51.370",
            CatalogRepository.extractAssetVersion("youtube-morphe-experimental-v21.51.370-all.apk"),
        )
        assertEquals(
            "8.0.2-dev.11",
            CatalogRepository.extractAssetVersion("microg-8.0.2-dev.11-icon-arm64-v8a.apk"),
        )
        assertTrue(
            CatalogRepository.assetVersionSortKey("21.51.370") >
                CatalogRepository.assetVersionSortKey("21.46.522"),
        )
    }
}
