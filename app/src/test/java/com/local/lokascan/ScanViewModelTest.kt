package com.local.lokascan

import com.local.lokascan.ui.APP_LICENSES
import com.local.lokascan.ui.theme.resolveIsDarkTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanViewModelTest {

    @Test
    fun sanitizePdfFileName_appendsPdfSuffixIdempotently() {
        assertEquals("Faktur Pajak 2026.pdf", sanitizePdfFileName("Faktur Pajak 2026", "20261201_113000"))
        assertEquals("Faktur Pajak 2026.pdf", sanitizePdfFileName("Faktur Pajak 2026.pdf", "20261201_113000"))
        assertEquals("Faktur Pajak 2026.pdf", sanitizePdfFileName("Faktur Pajak 2026.PDF", "20261201_113000"))
        assertEquals("nota.pdf", sanitizePdfFileName("nota.pdf.pdf", "20261201_113000"))
    }

    @Test
    fun sanitizePdfFileName_replacesIllegalCharacters() {
        assertEquals(
            "Surat_Kontrak_2026_final.pdf",
            sanitizePdfFileName("""Surat/Kontrak:2026*final?.pdf""", "20261201_113000"),
        )
        assertEquals(
            "a_b_c_d.pdf",
            sanitizePdfFileName("""a\b"c<d>|""", "20261201_113000"),
        )
    }

    @Test
    fun sanitizePdfFileName_fallsBackWhenBlankOrOnlyIllegalChars() {
        val ts = "20261201_113000"
        assertEquals("LokaScan_$ts.pdf", sanitizePdfFileName("", ts))
        assertEquals("LokaScan_$ts.pdf", sanitizePdfFileName("   ", ts))
        assertEquals("LokaScan_$ts.pdf", sanitizePdfFileName(".pdf", ts))
        assertEquals("LokaScan_$ts.pdf", sanitizePdfFileName("///:::***", ts))
        assertEquals("LokaScan_$ts.pdf", sanitizePdfFileName("...", ts))
    }

    @Test
    fun sanitizePdfFileName_truncatesVeryLongNames() {
        val longName = "a".repeat(150)
        val result = sanitizePdfFileName(longName, "20261201_113000")
        assertEquals("${"a".repeat(100)}.pdf", result)
    }

    @Test
    fun formatOcrPages_returnsEmptyForEmptyOrBlankPages() {
        assertEquals("", formatOcrPages(emptyList()))
        assertEquals("", formatOcrPages(listOf("")))
        assertEquals("", formatOcrPages(listOf("   ", "\n\t")))
    }

    @Test
    fun formatOcrPages_returnsTrimmedTextWithoutHeaderForSinglePage() {
        assertEquals("Ringkasan rapat", formatOcrPages(listOf("  Ringkasan rapat \n")))
    }

    @Test
    fun formatOcrPages_formatsMultiPageWithHalamanSeparator() {
        val formatted = formatOcrPages(listOf("Halaman satu", "Halaman dua"))
        assertEquals(
            "--- Halaman 1 ---\nHalaman satu\n\n--- Halaman 2 ---\nHalaman dua",
            formatted,
        )
    }

    @Test
    fun formatOcrPages_skipsBlankPagesAndKeepsOriginalPageNumbers() {
        val formatted = formatOcrPages(listOf("Isi awal", "   ", "Isi akhir"))
        assertEquals(
            "--- Halaman 1 ---\nIsi awal\n\n--- Halaman 3 ---\nIsi akhir",
            formatted,
        )
    }

    @Test
    fun normalizeRotation_mapsArbitraryAnglesToQuarterTurns() {
        assertEquals(0, PageImageProcessor.normalizeRotation(0))
        assertEquals(90, PageImageProcessor.normalizeRotation(90))
        assertEquals(180, PageImageProcessor.normalizeRotation(180))
        assertEquals(270, PageImageProcessor.normalizeRotation(270))
        assertEquals(0, PageImageProcessor.normalizeRotation(360))
        assertEquals(90, PageImageProcessor.normalizeRotation(450))
        assertEquals(270, PageImageProcessor.normalizeRotation(-90))
        assertEquals(180, PageImageProcessor.normalizeRotation(-180))
        assertEquals(90, PageImageProcessor.normalizeRotation(-270))
        assertEquals(0, PageImageProcessor.normalizeRotation(-360))
    }

    @Test
    fun calculateFitRect_centersSquareInsidePortraitA4WithMargin() {
        val rect = PageImageProcessor.calculateFitRect(
            srcWidth = 1000,
            srcHeight = 1000,
            dstWidth = 1240,
            dstHeight = 1754,
            margin = 36,
        )
        assertArrayEquals(intArrayOf(36, 293, 1204, 1461), rect)
    }

    @Test
    fun calculateFitRect_centersTallSourceInsideSquareBounds() {
        val rect = PageImageProcessor.calculateFitRect(
            srcWidth = 500,
            srcHeight = 2000,
            dstWidth = 1000,
            dstHeight = 1000,
            margin = 50,
        )
        assertArrayEquals(intArrayOf(387, 50, 612, 950), rect)
    }

    @Test
    fun calculateFitRect_handlesInvalidSourceDimensionsSafely() {
        val rect = PageImageProcessor.calculateFitRect(
            srcWidth = 0,
            srcHeight = -10,
            dstWidth = 1000,
            dstHeight = 800,
            margin = 40,
        )
        assertArrayEquals(intArrayOf(40, 40, 960, 760), rect)
    }

    @Test
    fun pageFilter_containsAllSixDocumentFilters() {
        assertEquals(
            listOf(
                PageFilter.ORIGINAL,
                PageFilter.COLOR_ENHANCE,
                PageFilter.GRAYSCALE,
                PageFilter.DOCUMENT_CONTRAST,
                PageFilter.BLACK_AND_WHITE,
                PageFilter.WARM_PAPER,
            ),
            PageFilter.entries,
        )
    }

    @Test
    fun appLanguage_fromCodeResolvesKnownAndFallsBackToIndonesian() {
        assertEquals(AppLanguage.ID, AppLanguage.fromCode("id"))
        assertEquals(AppLanguage.ID, AppLanguage.fromCode("ID"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("EN"))
        assertEquals(AppLanguage.ID, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.ID, AppLanguage.fromCode(""))
        assertEquals(AppLanguage.ID, AppLanguage.fromCode("fr"))
    }

    @Test
    fun reorderList_movesItemsAcrossIndicesAndIgnoresInvalidBounds() {
        val pages = listOf("p1", "p2", "p3", "p4")
        assertEquals(listOf("p2", "p3", "p1", "p4"), reorderList(pages, 0, 2))
        assertEquals(listOf("p1", "p4", "p2", "p3"), reorderList(pages, 3, 1))
        assertEquals(pages, reorderList(pages, 1, 1))
        assertEquals(pages, reorderList(pages, -1, 2))
        assertEquals(pages, reorderList(pages, 0, 9))
    }

    @Test
    fun appLicenses_listsLokaScanAndCoreDependenciesWithoutDuplicates() {
        val names = APP_LICENSES.map { it.name }
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.contains("LokaScan"))
        assertTrue(names.contains("Jetpack Compose"))
        assertTrue(names.contains("Google ML Kit Document Scanner"))
        assertTrue(names.contains("Google ML Kit Text Recognition"))
        assertTrue(APP_LICENSES.all { it.text.isNotBlank() && it.artifacts.isNotBlank() })
        val lokaScanEntry = APP_LICENSES.first { it.name == "LokaScan" }
        assertEquals("github.com/zerabyte88/LokaScan", lokaScanEntry.artifacts)
    }

    @Test
    fun appThemeMode_fromKeyResolvesAllModesAndFallsBackToAuto() {
        assertEquals(AppThemeMode.AUTO, AppThemeMode.fromKey("auto"))
        assertEquals(AppThemeMode.AUTO, AppThemeMode.fromKey("AUTO"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey("light"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey("Light"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromKey("dark"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromKey(" DARK "))
        assertEquals(AppThemeMode.DEEP_DARK, AppThemeMode.fromKey("deep_dark"))
        assertEquals(AppThemeMode.DEEP_DARK, AppThemeMode.fromKey("DEEP_DARK"))
        assertEquals(AppThemeMode.AUTO, AppThemeMode.fromKey(null))
        assertEquals(AppThemeMode.AUTO, AppThemeMode.fromKey(""))
        assertEquals(AppThemeMode.AUTO, AppThemeMode.fromKey("   "))
        assertEquals(AppThemeMode.AUTO, AppThemeMode.fromKey("amoled"))
    }

    @Test
    fun resolveIsDarkTheme_handlesAllModesAcrossSystemLightAndDark() {
        assertFalse(resolveIsDarkTheme(AppThemeMode.AUTO, isSystemDark = false))
        assertTrue(resolveIsDarkTheme(AppThemeMode.AUTO, isSystemDark = true))

        assertFalse(resolveIsDarkTheme(AppThemeMode.LIGHT, isSystemDark = false))
        assertFalse(resolveIsDarkTheme(AppThemeMode.LIGHT, isSystemDark = true))

        assertTrue(resolveIsDarkTheme(AppThemeMode.DARK, isSystemDark = false))
        assertTrue(resolveIsDarkTheme(AppThemeMode.DARK, isSystemDark = true))

        assertTrue(resolveIsDarkTheme(AppThemeMode.DEEP_DARK, isSystemDark = false))
        assertTrue(resolveIsDarkTheme(AppThemeMode.DEEP_DARK, isSystemDark = true))
    }

    @Test
    fun pdfQuality_compactIsSmallerThanStandardAndPrefersRgb565() {
        assertTrue(PdfQuality.COMPACT.shortSidePx < PdfQuality.STANDARD.shortSidePx)
        assertTrue(PdfQuality.COMPACT.longSidePx < PdfQuality.STANDARD.longSidePx)
        assertTrue(PdfQuality.COMPACT.marginPx < PdfQuality.STANDARD.marginPx)
        assertFalse(PdfQuality.STANDARD.preferRgb565)
        assertTrue(PdfQuality.COMPACT.preferRgb565)
    }

    private data class FakePage(
        val id: Long,
        val rotationDegrees: Int,
        val filter: PageFilter,
    )

    @Test
    fun applyFilterToPages_updatesAllPagesAndReturnsSameListWhenUnchanged() {
        val pages = listOf(
            FakePage(id = 1L, rotationDegrees = 0, filter = PageFilter.ORIGINAL),
            FakePage(id = 2L, rotationDegrees = 90, filter = PageFilter.GRAYSCALE),
            FakePage(id = 3L, rotationDegrees = 180, filter = PageFilter.DOCUMENT_CONTRAST),
        )

        val updated = applyFilterToItems(
            items = pages,
            filter = PageFilter.DOCUMENT_CONTRAST,
            currentFilter = { it.filter },
            withFilter = { page, nextFilter -> page.copy(filter = nextFilter) },
        )
        assertNotSame(pages, updated)
        assertEquals(3, updated.size)
        assertTrue(updated.all { it.filter == PageFilter.DOCUMENT_CONTRAST })
        assertEquals(listOf(0, 90, 180), updated.map { it.rotationDegrees })

        val unchanged = applyFilterToItems(
            items = updated,
            filter = PageFilter.DOCUMENT_CONTRAST,
            currentFilter = { it.filter },
            withFilter = { page, nextFilter -> page.copy(filter = nextFilter) },
        )
        assertSame(updated, unchanged)

        val empty = emptyList<ScannedPage>()
        assertSame(empty, applyFilterToPages(empty, PageFilter.BLACK_AND_WHITE))
    }

    @Test
    fun formatTreeDocumentLabel_parsesCommonSafTreeDocumentIds() {
        assertEquals("Documents/Kuliah", formatTreeDocumentLabel("primary:Documents/Kuliah"))
        assertEquals("Internal Storage", formatTreeDocumentLabel("primary:"))
        assertEquals("Arsip", formatTreeDocumentLabel("1234-5678:Arsip"))
        assertEquals("Folder", formatTreeDocumentLabel(null))
        assertEquals("Folder", formatTreeDocumentLabel(""))
        assertEquals("Folder", formatTreeDocumentLabel("   "))
        assertEquals(DEFAULT_SAVE_LOCATION_LABEL, PdfSaveLocation.DefaultDocuments.displayLabel())
        assertEquals(
            "Documents/Kuliah",
            PdfSaveLocation.CustomFolder("content://tree", "Documents/Kuliah").displayLabel(),
        )
        assertEquals(
            DEFAULT_SAVE_LOCATION_LABEL,
            PdfSaveLocation.CustomFolder("content://tree", "   ").displayLabel(),
        )
    }

    @Test
    fun filterColorMatrixValues_returnsNullForOriginalAnd20FloatsForAllOtherFilters() {
        assertNull(PageImageProcessor.filterColorMatrixValues(PageFilter.ORIGINAL))

        val nonOriginalFilters = PageFilter.entries.filter { it != PageFilter.ORIGINAL }
        assertEquals(5, nonOriginalFilters.size)
        nonOriginalFilters.forEach { filter ->
            val values = PageImageProcessor.filterColorMatrixValues(filter)
            assertNotNull("Expected 20-float color matrix for $filter", values)
            assertEquals("Expected 20 elements for $filter", 20, values!!.size)
            assertTrue("Expected finite values for $filter", values.all { it.isFinite() })
        }
    }
}
