package com.designviewer.app

import com.designviewer.app.android.ThumbnailStore
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.AppSettings
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StilleStudioPhase1Test {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun thumbnailKeyIsDeterministicHex() {
        val uriA = "content://com.android.externalstorage.documents/document/primary:Plans/kaart.ai"
        val uriB = "content://com.android.externalstorage.documents/document/primary:Plans/poster.psd"

        val keyA1 = ThumbnailStore.keyForUri(uriA)
        val keyA2 = ThumbnailStore.keyForUri(uriA)
        val keyB = ThumbnailStore.keyForUri(uriB)

        assertEquals(24, keyA1.length)
        assertTrue(keyA1.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(keyA1, keyA2)
        assertNotEquals(keyA1, keyB)
    }

    @Test
    fun thumbnailStoreRetainOnlyAndDeleteCleanUpFiles() {
        val dir = tempFolder.newFolder("thumbs")
        val store = ThumbnailStore(dir)

        val keepUri = "content://example/keep.ai"
        val removeUri = "content://example/remove.psd"
        val orphanFile = File(dir, "orphan_file.jpg")

        store.fileForUri(keepUri).writeBytes(byteArrayOf(1, 2, 3))
        store.fileForUri(removeUri).writeBytes(byteArrayOf(4, 5, 6))
        orphanFile.writeBytes(byteArrayOf(7, 8, 9))

        assertTrue(store.hasThumbnail(keepUri))
        assertTrue(store.hasThumbnail(removeUri))

        store.retainOnly(setOf(keepUri))

        assertTrue(store.hasThumbnail(keepUri))
        assertFalse(store.hasThumbnail(removeUri))
        assertFalse(orphanFile.exists())

        store.deleteThumbnail(keepUri)
        assertFalse(store.hasThumbnail(keepUri))
    }

    @Test
    fun defaultAppSettingsMatchStilleStudioSpec() {
        val defaults = AppSettings()
        assertEquals(AppThemeMode.DARK, defaults.themeMode)
        assertTrue(defaults.backdropFollowsTheme)
        assertFalse(defaults.showGrid)
        assertFalse(defaults.showRulers)
        assertTrue(defaults.autoCollapsePanelOnTool)
        assertTrue(defaults.palmRejection)
        assertFalse(defaults.hasSeenQuickGuide)
    }

    @Test
    fun bilingualHomeStringsArePopulated() {
        listOf(AppLanguage.NL, AppLanguage.EN).forEach { lang ->
            val s = stringsFor(lang)
            assertTrue(s.openDesignFile.isNotBlank())
            assertTrue(s.allFormatsFilter.isNotBlank())
            assertTrue(s.pinned.isNotBlank())
            assertTrue(s.recentSection.isNotBlank())
            assertTrue(s.themeDark.isNotBlank())
            assertTrue(s.themeLight.isNotBlank())
            assertTrue(s.moreMenuTooltip.isNotBlank())
        }
    }
}
