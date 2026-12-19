package com.designviewer.app

import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.android.ThumbnailStore
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.ui.home.HomeNavSection
import com.designviewer.app.ui.home.HomeSortOption
import com.designviewer.app.ui.home.buildCardMetaText
import com.designviewer.app.ui.home.filterAndSortHomeFiles
import com.designviewer.app.ui.home.formatHomeDate
import com.designviewer.app.ui.home.formatHomeFileSize
import com.designviewer.app.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HomeGalleryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun thumbnailStoreDimensionsAre16By10AndClearAllResetsSize() {
        assertEquals(480, ThumbnailStore.THUMB_WIDTH)
        assertEquals(300, ThumbnailStore.THUMB_HEIGHT)

        val dir = tempFolder.newFolder("thumb_cache")
        val store = ThumbnailStore(dir)
        store.fileForUri("content://a.ai").writeBytes(ByteArray(1024))
        store.fileForUri("content://b.psd").writeBytes(ByteArray(2048))

        assertEquals(3072L, store.getCacheSizeBytes())
        store.clearAll()
        assertEquals(0L, store.getCacheSizeBytes())
    }

    @Test
    fun filterAndSortHomeFilesHandlesNavFormatSearchAndSorting() {
        val sample = listOf(
            RecentFileEntry("u1", "Stadsplan_Zuid.ai", "AI", lastOpenedMs = 1000L, isPinned = true, fileSizeBytes = 5_000_000),
            RecentFileEntry("u2", "Analyse_Water.psd", "PSD", lastOpenedMs = 3000L, isPinned = false, fileSizeBytes = 12_000_000),
            RecentFileEntry("u3", "Boekje.pdf", "PDF", lastOpenedMs = 2000L, isPinned = false, fileSizeBytes = 2_000_000)
        )

        val byRecent = filterAndSortHomeFiles(sample, HomeNavSection.ALL, null, "", HomeSortOption.LAST_OPENED)
        assertEquals(listOf("u2", "u3", "u1"), byRecent.map { it.uriString })

        val byName = filterAndSortHomeFiles(sample, HomeNavSection.ALL, null, "", HomeSortOption.NAME)
        assertEquals(listOf("u2", "u3", "u1"), byName.map { it.uriString })

        val byType = filterAndSortHomeFiles(sample, HomeNavSection.ALL, null, "", HomeSortOption.FILE_TYPE)
        assertEquals(listOf("u1", "u3", "u2"), byType.map { it.uriString })

        val pinnedOnly = filterAndSortHomeFiles(sample, HomeNavSection.PINNED, null, "", HomeSortOption.LAST_OPENED)
        assertEquals(listOf("u1"), pinnedOnly.map { it.uriString })

        val psdOnly = filterAndSortHomeFiles(sample, HomeNavSection.ALL, DesignFormat.PSD, "water", HomeSortOption.LAST_OPENED)
        assertEquals(listOf("u2"), psdOnly.map { it.uriString })
    }

    @Test
    fun recentSectionShowsOnlySixMostRecentlyOpenedFiles() {
        val sample = (1..7).map { index ->
            RecentFileEntry(
                uriString = "u$index",
                fileName = "File $index.ai",
                formatName = "AI",
                lastOpenedMs = index * 1_000L
            )
        }

        val recent = filterAndSortHomeFiles(
            sample,
            HomeNavSection.RECENT,
            selectedFormat = null,
            searchQuery = "",
            sortOption = HomeSortOption.NAME
        )

        assertEquals(listOf("u2", "u3", "u4", "u5", "u6", "u7"), recent.map { it.uriString })
    }

    @Test
    fun formatsFileSizeAndRelativeDatesBilingually() {
        assertEquals("14,2 MB", formatHomeFileSize((14.2 * 1024 * 1024).toLong(), AppLanguage.NL))
        assertEquals("14.2 MB", formatHomeFileSize((14.2 * 1024 * 1024).toLong(), AppLanguage.EN))

        val now = 1_760_000_000_000L
        assertEquals("Vandaag", formatHomeDate(now - 60_000L, now, "Vandaag", "Gisteren", AppLanguage.NL))
        assertEquals("Yesterday", formatHomeDate(now - 86_400_000L, now, "Today", "Yesterday", AppLanguage.EN))

        listOf(AppLanguage.NL, AppLanguage.EN).forEach { lang ->
            val s = stringsFor(lang)
            assertTrue(s.allFilesNav.isNotBlank())
            assertTrue(s.openFilePrimary.isNotBlank())
            assertTrue(s.sortLastOpened.isNotBlank())
            assertTrue(s.viewCompactList.isNotBlank())
            assertTrue(s.removeFromList.isNotBlank())
            assertTrue(s.backToFiles.isNotBlank())
            assertTrue(s.darkShort.isNotBlank())
            assertTrue(s.lightShort.isNotBlank())
            assertTrue(s.soloActiveBadge.isNotBlank())
            assertTrue(s.toolCompareHint.isNotBlank())
        }
    }

    @Test
    fun cardMetaTextNeverFallsBackToLongFormatDescription() {
        val now = 1_760_000_000_000L
        val withSize = RecentFileEntry("u1", "Kaart.ai", "AI", lastOpenedMs = now - 30_000L, fileSizeBytes = (16.1 * 1024 * 1024).toLong())
        val metaWithSize = buildCardMetaText(withSize, DesignFormat.AI, "Vandaag", "Gisteren", AppLanguage.NL, now)
        assertEquals("16,1 MB · Vandaag", metaWithSize)

        val withoutSize = RecentFileEntry("u2", "Oud.ai", "AI", lastOpenedMs = now - 30_000L, fileSizeBytes = 0L)
        val metaNoSize = buildCardMetaText(withoutSize, DesignFormat.AI, "Vandaag", "Gisteren", AppLanguage.NL, now)
        assertEquals("Vandaag", metaNoSize)
        assertFalse(metaNoSize.contains("Illustrator"))
    }
}
