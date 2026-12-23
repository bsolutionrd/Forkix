package com.forkix.app

import com.forkix.app.engine.CatalogAlertApp
import com.forkix.app.engine.CatalogAlertDetector
import com.forkix.app.engine.CatalogAlertMemory
import com.forkix.app.engine.CatalogUpdateAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogAlertDetectorTest {

    private fun app(id: String, name: String, featured: Boolean = false) =
        CatalogAlertApp(id = id, name = name, featuredPerez = featured)

    private fun update(
        pkg: String,
        version: String,
        name: String = pkg,
        morphe: Boolean = false,
    ) = CatalogUpdateAlert(
        packageName = pkg,
        appId = pkg,
        appName = name,
        latestVersion = version,
        isMorphe = morphe,
    )

    @Test
    fun firstRunSeedsCatalogWithoutAnnouncingExistingApps() {
        val catalog = listOf(
            app("plavia", "Plavia", featured = true),
            app("newpipe", "NewPipe"),
        )
        val detected = CatalogAlertDetector.detectNewApps(CatalogAlertMemory(), catalog)
        assertTrue(detected.seeded)
        assertTrue(detected.featured.isEmpty())
        assertTrue(detected.catalog.isEmpty())
        assertEquals(setOf("plavia", "newpipe"), detected.nextKnownCatalogIds)
        assertEquals(setOf("plavia"), detected.nextKnownFeaturedIds)
    }

    @Test
    fun detectsNewFeaturedPerezAppSeparatelyFromCatalogApps() {
        val memory = CatalogAlertMemory(
            seeded = true,
            knownCatalogIds = setOf("plavia", "newpipe"),
            knownFeaturedIds = setOf("plavia"),
        )
        val catalog = listOf(
            app("plavia", "Plavia", featured = true),
            app("blackblockads", "BlackBlockADS", featured = true),
            app("newpipe", "NewPipe"),
            app("organic-maps", "Organic Maps"),
        )
        val detected = CatalogAlertDetector.detectNewApps(memory, catalog)
        assertEquals(listOf("blackblockads"), detected.featured.map { it.id })
        assertEquals(listOf("organic-maps"), detected.catalog.map { it.id })
        assertTrue("blackblockads" in detected.nextKnownFeaturedIds)
        assertTrue("organic-maps" in detected.nextKnownCatalogIds)
    }

    @Test
    fun doesNotRepeatAlreadyKnownCatalogApps() {
        val memory = CatalogAlertMemory(
            seeded = true,
            knownCatalogIds = setOf("plavia", "newpipe"),
            knownFeaturedIds = setOf("plavia"),
        )
        val detected = CatalogAlertDetector.detectNewApps(
            memory,
            listOf(app("plavia", "Plavia", featured = true), app("newpipe", "NewPipe")),
        )
        assertTrue(detected.featured.isEmpty())
        assertTrue(detected.catalog.isEmpty())
    }

    @Test
    fun notifiesEachInstalledUpdateOnlyOncePerVersion() {
        val pending = listOf(
            update("org.schabi.newpipe", "1.2.0", "NewPipe"),
            update("app.morphe.android.youtube", "19.0.0", "YouTube Morphe", morphe = true),
        )
        val first = CatalogAlertDetector.detectFreshUpdates(emptySet(), pending)
        assertEquals(2, first.size)

        val notified = CatalogAlertDetector.nextNotifiedUpdateKeys(
            previous = emptySet(),
            currentUpdates = pending,
            newlyNotified = first,
        )
        val second = CatalogAlertDetector.detectFreshUpdates(notified, pending)
        assertTrue(second.isEmpty())
    }

    @Test
    fun notifiesAgainWhenInstalledAppGetsANewerVersion() {
        val previous = setOf(CatalogAlertDetector.updateKey("org.schabi.newpipe", "1.2.0"))
        val pending = listOf(update("org.schabi.newpipe", "1.3.0", "NewPipe"))
        val fresh = CatalogAlertDetector.detectFreshUpdates(previous, pending)
        assertEquals(listOf("1.3.0"), fresh.map { it.latestVersion })
    }

    @Test
    fun dropsNotifiedKeysWhenTheUpdateIsNoLongerPending() {
        val previous = setOf(
            CatalogAlertDetector.updateKey("org.schabi.newpipe", "1.2.0"),
            CatalogAlertDetector.updateKey("com.fsck.k9", "6.0"),
        )
        val stillPending = listOf(update("com.fsck.k9", "6.0", "K-9 Mail"))
        val next = CatalogAlertDetector.nextNotifiedUpdateKeys(
            previous = previous,
            currentUpdates = stillPending,
            newlyNotified = emptyList(),
        )
        assertEquals(setOf(CatalogAlertDetector.updateKey("com.fsck.k9", "6.0")), next)
        assertFalse(CatalogAlertDetector.updateKey("org.schabi.newpipe", "1.2.0") in next)
    }

    @Test
    fun updateKeyIgnoresVersionPrefixAndCase() {
        assertEquals(
            CatalogAlertDetector.updateKey("Org.Schabi.NewPipe", "v1.2.0"),
            CatalogAlertDetector.updateKey("org.schabi.newpipe", "1.2.0"),
        )
    }

    @Test
    fun buildsSpanishNotificationCopy() {
        val featured = listOf(app("blackblockads", "BlackBlockADS", featured = true))
        assertEquals("Nueva app de Perez Systems", CatalogAlertDetector.featuredNotificationTitle(1))
        assertEquals(
            "BlackBlockADS ya está en Apps de Perez Systems.",
            CatalogAlertDetector.featuredNotificationText(featured),
        )

        val catalog = listOf(app("organic-maps", "Organic Maps"), app("osmand", "OsmAnd"))
        assertEquals("Nuevas apps en el catálogo", CatalogAlertDetector.catalogNotificationTitle(2))
        assertEquals(
            "Organic Maps y OsmAnd se agregaron al catálogo de FORKIX.",
            CatalogAlertDetector.catalogNotificationText(catalog),
        )

        val updates = listOf(
            update("org.schabi.newpipe", "1.2.0", "NewPipe"),
            update("app.morphe.android.youtube", "19.0.0", "YouTube Morphe", morphe = true),
        )
        assertEquals("Actualizaciones disponibles", CatalogAlertDetector.updatesNotificationTitle(2))
        assertTrue(CatalogAlertDetector.updatesNotificationText(updates).contains("Morphe"))
    }
}
