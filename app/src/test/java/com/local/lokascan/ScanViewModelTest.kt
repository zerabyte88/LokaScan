package com.local.lokascan

import com.local.lokascan.ui.APP_LICENSES
import com.local.lokascan.ui.theme.resolveIsDarkTheme
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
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
    fun formatOcrPages_formatsMultiPageWithEnglishPageSeparator() {
        val formatted = formatOcrPages(listOf("First page", "Second page"), AppLanguage.EN)
        assertEquals(
            "--- Page 1 ---\nFirst page\n\n--- Page 2 ---\nSecond page",
            formatted,
        )
    }

    @Test
    fun formatOcrPages_skipsBlankPagesAndKeepsOriginalPageNumbers() {
        val formattedId = formatOcrPages(listOf("Isi awal", "   ", "Isi akhir"), AppLanguage.ID)
        assertEquals(
            "--- Halaman 1 ---\nIsi awal\n\n--- Halaman 3 ---\nIsi akhir",
            formattedId,
        )
        val formattedEn = formatOcrPages(listOf("Start", "   ", "End"), AppLanguage.EN)
        assertEquals(
            "--- Page 1 ---\nStart\n\n--- Page 3 ---\nEnd",
            formattedEn,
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
        assertEquals("Internal Storage", formatTreeDocumentLabel("primary:", AppLanguage.EN))
        assertEquals("Penyimpanan internal", formatTreeDocumentLabel("primary:", AppLanguage.ID))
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
        assertEquals(
            DEFAULT_IMAGE_SAVE_LOCATION_LABEL,
            ImageSaveLocation.DefaultPictures.displayLabel(),
        )
        assertEquals(
            "Pictures/ScanKTP",
            ImageSaveLocation.CustomFolder("content://tree", "Pictures/ScanKTP").displayLabel(),
        )
        assertEquals(
            DEFAULT_IMAGE_SAVE_LOCATION_LABEL,
            ImageSaveLocation.CustomFolder("content://tree", "   ").displayLabel(),
        )
    }

    @Test
    fun cacheDirectoryHelpers_computeAndClearWhileKeepingProtectedFiles() {
        val tempRoot = java.nio.file.Files.createTempDirectory("lokascan_cache_test_").toFile()
        try {
            val subDir = java.io.File(tempRoot, "shared_imports").apply { mkdirs() }
            val protectedFile = java.io.File(subDir, "active_page.jpg").apply {
                writeBytes(ByteArray(300))
            }
            val staleFile = java.io.File(subDir, "old_import.pdf").apply {
                writeBytes(ByteArray(700))
            }
            val tempPdf = java.io.File(tempRoot, "lokascan_pdf_render_1.pdf").apply {
                writeBytes(ByteArray(500))
            }
            val protectedPaths = setOf(protectedFile.canonicalPath)

            assertEquals(1200L, PdfToolsEngine.computeDirectorySizeBytes(tempRoot, protectedPaths))

            val freed = PdfToolsEngine.clearDirectoryContents(tempRoot, protectedPaths, deleteRoot = false)
            assertEquals(1200L, freed)
            assertTrue(protectedFile.exists())
            assertFalse(staleFile.exists())
            assertFalse(tempPdf.exists())
            assertEquals(0L, PdfToolsEngine.computeDirectorySizeBytes(tempRoot, protectedPaths))
        } finally {
            tempRoot.deleteRecursively()
        }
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

    @Test
    fun requiresLocalProcessing_returnsTrueOnlyForLocalDocumentFilters() {
        assertTrue(PageImageProcessor.requiresLocalProcessing(PageFilter.DOCUMENT_CONTRAST))
        assertTrue(PageImageProcessor.requiresLocalProcessing(PageFilter.BLACK_AND_WHITE))
        assertTrue(PageImageProcessor.requiresLocalProcessing(PageFilter.COLOR_ENHANCE))

        assertFalse(PageImageProcessor.requiresLocalProcessing(PageFilter.ORIGINAL))
        assertFalse(PageImageProcessor.requiresLocalProcessing(PageFilter.GRAYSCALE))
        assertFalse(PageImageProcessor.requiresLocalProcessing(PageFilter.WARM_PAPER))
    }

    @Test
    fun serializeAndDeserializePageRecords_roundTripsAndIgnoresMalformedEntries() {
        val original = listOf(
            PersistedPageRecord(
                id = 1L,
                uriString = "content://com.example/page/1",
                rotationDegrees = 0,
                filter = PageFilter.ORIGINAL,
            ),
            PersistedPageRecord(
                id = 42L,
                uriString = "file:///cache/scan|pipe|name.jpg?x=1&y=2",
                rotationDegrees = -90,
                filter = PageFilter.DOCUMENT_CONTRAST,
            ),
            PersistedPageRecord(
                id = 99L,
                uriString = "content://com.example/page/3",
                rotationDegrees = 450,
                filter = PageFilter.COLOR_ENHANCE,
            ),
        )

        val encoded = serializePageRecords(original)
        val decoded = deserializePageRecords(encoded)

        assertEquals(3, decoded.size)
        assertEquals(original[0], decoded[0])
        assertEquals(
            original[1].copy(rotationDegrees = 270),
            decoded[1],
        )
        assertEquals(
            original[2].copy(rotationDegrees = 90),
            decoded[2],
        )

        val withMalformed = listOf(
            "bad-entry-without-pipes",
            "notANumber|0|ORIGINAL|content://a",
            "5|180|UNKNOWN_FILTER|content://fallback-filter",
            "6|90|GRAYSCALE|   ",
        )
        val parsed = deserializePageRecords(withMalformed)
        assertEquals(1, parsed.size)
        assertEquals(5L, parsed[0].id)
        assertEquals(180, parsed[0].rotationDegrees)
        assertEquals(PageFilter.ORIGINAL, parsed[0].filter)
        assertEquals("content://fallback-filter", parsed[0].uriString)

        assertTrue(deserializePageRecords(null).isEmpty())
        assertTrue(deserializePageRecords(emptyList()).isEmpty())
    }

    @Test
    fun resolveRestoredNextPageId_preventsIdCollisionsAndEnforcesMinimumOne() {
        assertEquals(1L, resolveRestoredNextPageId(null, emptyList()))
        assertEquals(1L, resolveRestoredNextPageId(0L, emptyList()))
        assertEquals(1L, resolveRestoredNextPageId(-5L, emptyList()))
        assertEquals(11L, resolveRestoredNextPageId(5L, listOf(2L, 10L, 4L)))
        assertEquals(20L, resolveRestoredNextPageId(20L, listOf(2L, 10L)))
    }

    @Test
    fun deleteItemWithSnapshot_andRestoreItemAtIndex_restoresExactMiddleIndexAndMetadata() {
        val pages = listOf(
            FakePage(id = 1L, rotationDegrees = 0, filter = PageFilter.ORIGINAL),
            FakePage(id = 2L, rotationDegrees = 90, filter = PageFilter.DOCUMENT_CONTRAST),
            FakePage(id = 3L, rotationDegrees = 180, filter = PageFilter.WARM_PAPER),
        )

        val result = deleteItemWithSnapshot(
            items = pages,
            predicate = { it.id == 2L },
            sourcePdfUri = "content://source.pdf",
            hasEdits = false,
            savedDownloadUri = "content://saved.pdf",
            savedFileName = "Doc.pdf",
            savedLocationLabel = DEFAULT_SAVE_LOCATION_LABEL,
        )

        assertNotNull(result)
        assertFalse(result!!.clearedAll)
        assertEquals(listOf(1L, 3L), result.remaining.map { it.id })
        assertEquals(1, result.snapshot.index)
        assertEquals(pages[1], result.snapshot.item)
        assertEquals("content://source.pdf", result.snapshot.previousSourcePdfUri)
        assertFalse(result.snapshot.previousHasEdits)
        assertEquals("content://saved.pdf", result.snapshot.previousSavedDownloadUri)
        assertEquals("Doc.pdf", result.snapshot.previousSavedFileName)
        assertEquals(DEFAULT_SAVE_LOCATION_LABEL, result.snapshot.previousSavedLocationLabel)

        val restored = restoreItemAtIndex(
            items = result.remaining,
            item = result.snapshot.item,
            originalIndex = result.snapshot.index,
        )
        assertEquals(pages, restored)
    }

    @Test
    fun deleteItemWithSnapshot_andRestoreItemAtIndex_handlesLastPageAndMissingItem() {
        val single = listOf(FakePage(id = 7L, rotationDegrees = 270, filter = PageFilter.BLACK_AND_WHITE))

        assertNull(
            deleteItemWithSnapshot(
                items = single,
                predicate = { it.id == 999L },
                sourcePdfUri = null,
                hasEdits = false,
                savedDownloadUri = null,
                savedFileName = null,
                savedLocationLabel = null,
            ),
        )

        val deletedLast = deleteItemWithSnapshot(
            items = single,
            predicate = { it.id == 7L },
            sourcePdfUri = "content://single.pdf",
            hasEdits = false,
            savedDownloadUri = null,
            savedFileName = null,
            savedLocationLabel = null,
        )
        assertNotNull(deletedLast)
        assertTrue(deletedLast!!.clearedAll)
        assertTrue(deletedLast.remaining.isEmpty())
        assertEquals(0, deletedLast.snapshot.index)
        assertEquals("content://single.pdf", deletedLast.snapshot.previousSourcePdfUri)

        val restored = restoreItemAtIndex(
            items = deletedLast.remaining,
            item = deletedLast.snapshot.item,
            originalIndex = deletedLast.snapshot.index,
        )
        assertEquals(single, restored)

        // Out-of-bounds indices clamp cleanly
        assertEquals(single, restoreItemAtIndex(emptyList(), single[0], originalIndex = 5))
        assertEquals(single, restoreItemAtIndex(emptyList(), single[0], originalIndex = -3))
    }

    @Test
    fun consumeStatusAndErrorMessages_operateIndependently() {
        val initial = ScanUiState(
            canUndoDelete = true,
            statusMessage = "Page 01 deleted",
            statusMessageId = 7L,
            errorMessage = "Save failed",
        )

        val afterConsumeStatus = applyConsumeStatusMessage(initial)
        assertNull(afterConsumeStatus.statusMessage)
        assertFalse(afterConsumeStatus.canUndoDelete)
        assertEquals(7L, afterConsumeStatus.statusMessageId)
        assertEquals("Save failed", afterConsumeStatus.errorMessage)

        val afterConsumeError = applyConsumeErrorMessage(initial)
        assertNull(afterConsumeError.errorMessage)
        assertEquals("Page 01 deleted", afterConsumeError.statusMessage)
        assertTrue(afterConsumeError.canUndoDelete)
        assertEquals(7L, afterConsumeError.statusMessageId)
    }

    @Test
    fun progressAndCancelHelpers_updateProgressAndResetAllBusyFlags() {
        val busy = ScanUiState(
            isSavingPdf = true,
            isRunningOcr = true,
            isExportingImage = true,
            canUndoDelete = true,
            statusMessageId = 3L,
            errorMessage = "Existing warning",
        )

        val progressed = applyProgressUpdate(busy, current = 4, total = 10)
        assertEquals(4, progressed.busyProgressCurrent)
        assertEquals(10, progressed.busyProgressTotal)

        val clampedProgress = applyProgressUpdate(busy, current = -2, total = 0)
        assertEquals(0, clampedProgress.busyProgressCurrent)
        assertEquals(1, clampedProgress.busyProgressTotal)

        val cancelled = applyCancelActiveTaskState(
            state = progressed,
            cancelledMessage = "Process cancelled",
            nextMessageId = 4L,
        )
        assertFalse(cancelled.isSavingPdf)
        assertFalse(cancelled.isRunningOcr)
        assertFalse(cancelled.isExportingImage)
        assertNull(cancelled.busyProgressCurrent)
        assertNull(cancelled.busyProgressTotal)
        assertFalse(cancelled.canUndoDelete)
        assertEquals("Process cancelled", cancelled.statusMessage)
        assertEquals(4L, cancelled.statusMessageId)
        assertEquals("Existing warning", cancelled.errorMessage)
    }

    @Test
    fun computeThumbnailCacheMaxSizeKb_clampsBetween4MbAnd16Mb() {
        assertEquals(4 * 1024, computeThumbnailCacheMaxSizeKb(0L))
        assertEquals(4 * 1024, computeThumbnailCacheMaxSizeKb(32L * 1024 * 1024))
        assertEquals(8 * 1024, computeThumbnailCacheMaxSizeKb(128L * 1024 * 1024))
        assertEquals(16 * 1024, computeThumbnailCacheMaxSizeKb(512L * 1024 * 1024))
    }

    @Test
    fun defaultJpegFileName_andTwoDigitPageFormatting_padSingleDigits() {
        assertEquals("01", formatTwoDigitPageNumber(0))
        assertEquals("01", formatTwoDigitPageNumber(1))
        assertEquals("09", formatTwoDigitPageNumber(9))
        assertEquals("10", formatTwoDigitPageNumber(10))
        assertEquals("LokaScan_20261203_091500_p03.jpg", defaultJpegFileName("20261203_091500", 3))
        assertEquals("LokaScan_20261203_091500_p12.jpg", defaultJpegFileName("20261203_091500", 12))
    }

    @Test
    fun prependRecentExport_ordersNewestFirstDeduplicatesByUriAndCapsAtMax() {
        val initial = (1..MAX_RECENT_EXPORTS).map { i ->
            RecentExport(
                uri = "content://docs/$i",
                fileName = "Doc_$i.pdf",
                locationLabel = DEFAULT_SAVE_LOCATION_LABEL,
                pageCount = i,
                savedAtMillis = i * 1000L,
            )
        }

        // Prepending an existing URI moves it to index 0 with updated metadata and no duplicate
        val updatedExisting = RecentExport(
            uri = "content://docs/5",
            fileName = "Doc_5_updated.pdf",
            locationLabel = "Documents/Custom",
            pageCount = 12,
            savedAtMillis = 50_000L,
        )
        val deduped = prependRecentExport(initial, updatedExisting)
        assertEquals(MAX_RECENT_EXPORTS, deduped.size)
        assertEquals(updatedExisting, deduped.first())
        assertEquals(1, deduped.count { it.uri == "content://docs/5" })
        assertEquals("content://docs/1", deduped[1].uri)
        assertEquals("content://docs/$MAX_RECENT_EXPORTS", deduped.last().uri)

        // Prepending a brand-new URI drops the oldest entry beyond MAX_RECENT_EXPORTS
        val newest = RecentExport(
            uri = "content://docs/${MAX_RECENT_EXPORTS + 1}",
            fileName = "Doc_${MAX_RECENT_EXPORTS + 1}.pdf",
            locationLabel = DEFAULT_SAVE_LOCATION_LABEL,
            pageCount = 2,
            savedAtMillis = 60_000L,
        )
        val capped = prependRecentExport(deduped, newest)
        assertEquals(MAX_RECENT_EXPORTS, capped.size)
        assertEquals(newest, capped.first())
        assertFalse(capped.any { it.uri == "content://docs/$MAX_RECENT_EXPORTS" })

        // Blank URI is ignored and maxItems <= 0 yields empty list
        val blankEntry = newest.copy(uri = "   ")
        assertEquals(capped, prependRecentExport(capped, blankEntry))
        assertTrue(prependRecentExport(capped, newest, maxItems = 0).isEmpty())
        assertTrue(prependRecentExport(capped, newest, maxItems = -1).isEmpty())
    }

    @Test
    fun encodeAndDecodeRecentExports_roundTripsSpecialCharsAndIgnoresCorruptLines() {
        val entries = listOf(
            RecentExport(
                uri = "content://com.example.docs/tree/primary%3ADocs/document/1?a=1&b=2",
                fileName = "Faktur Pajak\t2026\nFinal (100%)+Salinan.pdf",
                locationLabel = "Documents/Arsip & Pajak",
                pageCount = 4,
                savedAtMillis = 1_764_800_000_000L,
            ),
            RecentExport(
                uri = "content://com.example.docs/2",
                fileName = "KTP_Verifikasi.pdf",
                locationLabel = DEFAULT_SAVE_LOCATION_LABEL,
                pageCount = 1,
                savedAtMillis = 1_764_800_123_456L,
            ),
        )

        val encoded = encodeRecentExports(entries)
        assertEquals(entries, decodeRecentExports(encoded))

        // Blank/null input returns empty
        assertEquals("", encodeRecentExports(emptyList()))
        assertTrue(decodeRecentExports(null).isEmpty())
        assertTrue(decodeRecentExports("").isEmpty())
        assertTrue(decodeRecentExports("   \n\t\n  ").isEmpty())

        // Corrupt lines are skipped without dropping valid lines
        val mixed = listOf(
            "too\tfew\tfields",
            "content%3A%2F%2Fbad-percent\t%ZZbad\tLoc\t2\t100",
            "content%3A%2F%2Fneg-pages\tDoc.pdf\tLoc\t-1\t100",
            "content%3A%2F%2Fbad-time\tDoc.pdf\tLoc\t2\tnotLong",
            "\tBlankUri.pdf\tLoc\t2\t100",
            encoded,
        ).joinToString("\n")
        assertEquals(entries, decodeRecentExports(mixed))
    }

    @Test
    fun calculateIdCardSlotRects_buildsSymmetricTopAndBottomSlotsAt72PercentWidth() {
        val (topSlot, bottomSlot) = PageImageProcessor.calculateIdCardSlotRects(
            pageWidth = 1240,
            pageHeight = 1754,
            margin = 36,
            gap = 54,
        )

        assertEquals(4, topSlot.size)
        assertEquals(4, bottomSlot.size)

        // Printable width = 1240 - 72 = 1168; 72% ≈ 841, centered symmetrically
        val topWidth = topSlot[2] - topSlot[0]
        val bottomWidth = bottomSlot[2] - bottomSlot[0]
        assertEquals(841, topWidth)
        assertEquals(topWidth, bottomWidth)
        assertEquals(topSlot[0], bottomSlot[0])
        assertEquals(topSlot[2], bottomSlot[2])
        assertTrue(topSlot[0] >= 36 && topSlot[2] <= 1240 - 36)
        assertTrue(kotlin.math.abs(topSlot[0] - (1240 - topSlot[2])) <= 1)

        // Vertical symmetry, exact gap, no overlap, within margins
        val topHeight = topSlot[3] - topSlot[1]
        val bottomHeight = bottomSlot[3] - bottomSlot[1]
        assertEquals(topHeight, bottomHeight)
        assertTrue(topHeight > 0)
        assertEquals(54, bottomSlot[1] - topSlot[3])
        assertTrue(topSlot[1] >= 36 && bottomSlot[3] <= 1754 - 36)

        // Degenerate dimensions never produce negative or inverted rects
        val (tinyTop, tinyBottom) = PageImageProcessor.calculateIdCardSlotRects(
            pageWidth = 0,
            pageHeight = 0,
            margin = -10,
            gap = 500,
        )
        assertTrue(tinyTop[2] > tinyTop[0] && tinyTop[3] > tinyTop[1])
        assertTrue(tinyBottom[2] > tinyBottom[0] && tinyBottom[3] > tinyBottom[1])
    }

    @Test
    fun sanitizeWatermarkText_collapsesWhitespaceAndEnforcesMaxLength() {
        assertEquals("", PageImageProcessor.sanitizeWatermarkText("   \n\t  "))
        assertEquals(
            "HANYA UNTUK VERIFIKASI 04/12/2026",
            PageImageProcessor.sanitizeWatermarkText("  HANYA\n\tUNTUK   VERIFIKASI  04/12/2026  "),
        )
        assertEquals("a".repeat(80), PageImageProcessor.sanitizeWatermarkText("a".repeat(120)))
        assertEquals("hello", PageImageProcessor.sanitizeWatermarkText("hello world", maxLength = 6))
        assertEquals("", PageImageProcessor.sanitizeWatermarkText("CONFIDENTIAL", maxLength = 0))
    }

    @Test
    fun calculatePdfRenderSize_scalesProportionallyAndHandlesInvalidDimensions() {
        // Portrait A4 (595 x 842 pt) scaled to max 2048px
        val (portraitW, portraitH) = PageImageProcessor.calculatePdfRenderSize(595, 842, 2048)
        assertEquals(2048, portraitH)
        assertEquals(1447, portraitW)

        // Landscape scaled to max 1000px
        val (landW, landH) = PageImageProcessor.calculatePdfRenderSize(800, 400, 1000)
        assertEquals(1000, landW)
        assertEquals(500, landH)

        // Square scaled down
        assertEquals(512 to 512, PageImageProcessor.calculatePdfRenderSize(1024, 1024, 512))

        // Invalid page dimensions fall back safely to square safeMax
        assertEquals(1024 to 1024, PageImageProcessor.calculatePdfRenderSize(0, 842, 1024))
        assertEquals(1024 to 1024, PageImageProcessor.calculatePdfRenderSize(595, -10, 1024))
        assertEquals(1 to 1, PageImageProcessor.calculatePdfRenderSize(595, 842, 0))
    }

    @Test
    fun shouldCopySourcePdf_onlyAllowsDirectCopyWhenUnmodifiedStandardAndNoWatermark() {
        assertTrue(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
            ),
        )
        assertTrue(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "   ",
            ),
        )
        // PDF-only scan (no individual page bitmaps) still copies when standard and no watermark
        assertTrue(
            shouldCopySourcePdf(
                hasPages = false,
                hasSourcePdf = true,
                quality = PdfQuality.COMPACT,
                hasEdits = true,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
            ),
        )
        // Any modification, compact quality with pages, ID Card layout, watermark, or missing source disables copy
        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = false,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
            ),
        )
        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.COMPACT,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
            ),
        )
        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = true,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
            ),
        )
        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.ID_CARD,
                watermarkText = "",
            ),
        )
        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "CONFIDENTIAL",
            ),
        )
    }

    @Test
    fun defaultWatermarkedPdfName_sanitizesStripsPdfSuffixAndFallsBack() {
        val ts = "20261204_100000"
        assertEquals("Kontrak 2026_watermark", defaultWatermarkedPdfName("Kontrak 2026.pdf", ts))
        assertEquals("Nota_watermark", defaultWatermarkedPdfName("Nota.PDF.pdf", ts))
        assertEquals("Surat_Resmi_watermark", defaultWatermarkedPdfName("Surat/Resmi:*.pdf", ts))
        assertEquals("LokaScan_${ts}_watermark", defaultWatermarkedPdfName("", ts))
        assertEquals("LokaScan_${ts}_watermark", defaultWatermarkedPdfName("///:::.pdf", ts))

        val longName = "x".repeat(140)
        val result = defaultWatermarkedPdfName(longName, ts)
        assertTrue(result.endsWith("_watermark"))
        assertEquals(100, result.length)
    }

    @Test
    fun pdfPageImageFileName_padsDigitsAccordingToTotalPagesAndSanitizesStem() {
        assertEquals("Laporan_p01.jpg", pdfPageImageFileName("Laporan.pdf", pageNumber = 1, totalPages = 5))
        assertEquals("Laporan_p09.jpg", pdfPageImageFileName("Laporan.PDF", pageNumber = 9, totalPages = 99))
        assertEquals("Laporan_p007.jpg", pdfPageImageFileName("Laporan.pdf", pageNumber = 7, totalPages = 120))
        assertEquals("Laporan_p120.jpg", pdfPageImageFileName("Laporan.pdf", pageNumber = 120, totalPages = 120))
        assertEquals("Surat_2026_p02.jpg", pdfPageImageFileName("Surat/2026:*.pdf", pageNumber = 2, totalPages = 10))
        assertEquals("LokaScan_p01.jpg", pdfPageImageFileName("   ", pageNumber = 0, totalPages = 0))
    }

    @Test
    fun formatFileSizeBytes_formatsBytesKilobytesMegabytesAndGigabytes() {
        assertEquals("0 B", formatFileSizeBytes(-100L))
        assertEquals("0 B", formatFileSizeBytes(0L))
        assertEquals("512 B", formatFileSizeBytes(512L))
        assertEquals("1023 B", formatFileSizeBytes(1023L))
        assertEquals("1.0 KB", formatFileSizeBytes(1024L))
        assertEquals("1.5 KB", formatFileSizeBytes(1536L))
        assertEquals("1.0 MB", formatFileSizeBytes(1024L * 1024L))
        assertEquals("2.5 MB", formatFileSizeBytes(2_621_440L))
        assertEquals("1.00 GB", formatFileSizeBytes(1024L * 1024L * 1024L))
        assertEquals("1.25 GB", formatFileSizeBytes(1_342_177_280L))
    }

    @Test
    fun applyPdfPageRotation_normalizesCombinedQuarterTurns() {
        assertEquals(90, applyPdfPageRotation(0, 90))
        assertEquals(0, applyPdfPageRotation(270, 90))
        assertEquals(0, applyPdfPageRotation(180, 180))
        assertEquals(270, applyPdfPageRotation(0, -90))
        assertEquals(90, applyPdfPageRotation(90, 360))
        assertEquals(180, applyPdfPageRotation(270, 270))
    }

    @Test
    fun pdfToolsDefaultNames_sanitizeStripPdfSuffixTruncateAndFallback() {
        val ts = "20261204_102000"
        assertEquals("LokaScan_Merged_$ts", defaultMergedPdfName(ts))

        assertEquals("Laporan 2026_edited", defaultEditedPdfName("Laporan 2026.pdf", ts))
        assertEquals("Nota_edited", defaultEditedPdfName("Nota.PDF.pdf", ts))
        assertEquals("Surat_Resmi_edited", defaultEditedPdfName("Surat/Resmi:*.pdf", ts))
        assertEquals("LokaScan_${ts}_edited", defaultEditedPdfName("   ", ts))
        val longEdited = defaultEditedPdfName("a".repeat(150), ts)
        assertTrue(longEdited.endsWith("_edited"))
        assertEquals(100, longEdited.length)

        assertEquals("Arsip Scan_compressed", defaultCompressedPdfName("Arsip Scan.pdf", ts))
        assertEquals("Faktur_compressed", defaultCompressedPdfName("Faktur.PDF", ts))
        assertEquals("LokaScan_${ts}_compressed", defaultCompressedPdfName("///:::.pdf", ts))
        val longCompressed = defaultCompressedPdfName("b".repeat(150), ts)
        assertTrue(longCompressed.endsWith("_compressed"))
        assertEquals(100, longCompressed.length)
    }

    @Test
    fun buildInitialPdfPageOperations_mapsZeroBasedIndicesAndHandlesNonPositiveCounts() {
        assertTrue(buildInitialPdfPageOperations(-5).isEmpty())
        assertTrue(buildInitialPdfPageOperations(0).isEmpty())
        assertEquals(
            listOf(
                PdfPageOperation(originalPageIndex = 0, extraRotationDegrees = 0),
                PdfPageOperation(originalPageIndex = 1, extraRotationDegrees = 0),
                PdfPageOperation(originalPageIndex = 2, extraRotationDegrees = 0),
            ),
            buildInitialPdfPageOperations(3),
        )
    }

    @Test
    fun pdfCompressionLevel_andPhase2LicenseAndBusyCancelAreConsistent() {
        assertTrue(PdfCompressionLevel.LIGHT.jpegQuality > PdfCompressionLevel.MEDIUM.jpegQuality)
        assertTrue(PdfCompressionLevel.MEDIUM.jpegQuality > PdfCompressionLevel.EXTREME.jpegQuality)
        assertTrue(PdfCompressionLevel.LIGHT.maxImageDimensionPx > PdfCompressionLevel.MEDIUM.maxImageDimensionPx)
        assertTrue(PdfCompressionLevel.MEDIUM.maxImageDimensionPx > PdfCompressionLevel.EXTREME.maxImageDimensionPx)

        val pdfBoxEntry = APP_LICENSES.firstOrNull { it.name == "PdfBox-Android" }
        assertNotNull(pdfBoxEntry)
        assertEquals("com.tom-roush:pdfbox-android", pdfBoxEntry!!.artifacts)
        assertEquals("Apache License 2.0", pdfBoxEntry.licenseType)

        val cancelling = applyCancelActiveTaskState(
            state = ScanUiState(busyTaskKind = BusyTaskKind.COMPRESSING_PDF, isSavingPdf = true),
            cancelledMessage = "Cancelled",
            nextMessageId = 9L,
        )
        assertEquals(BusyTaskKind.NONE, cancelling.busyTaskKind)
        assertFalse(cancelling.isSavingPdf)
    }

    @Test
    fun docxWriter_escapeXml_escapesSpecialCharsAndStripsIllegalControlChars() {
        assertEquals("", DocxWriter.escapeXml(""))
        assertEquals(
            "A &amp; B &lt;tag attr=&quot;1&quot;&gt;it&apos;s&lt;/tag&gt;",
            DocxWriter.escapeXml("""A & B <tag attr="1">it's</tag>"""),
        )
        // Keeps \t, \n, \r and valid characters; removes illegal XML 1.0 control chars and noncharacters
        val dirty = "OK\tline1\nline2\r\u0000\u0008\u000B\u000C\u001F\uFFFE\uFFFFEnd"
        assertEquals("OK\tline1\nline2\rEnd", DocxWriter.escapeXml(dirty))

        // Valid surrogate pair preserved; lone surrogates stripped
        val withSurrogates = "Doc \uD83D\uDCC4 \uD800lone\uDC00"
        assertEquals("Doc \uD83D\uDCC4 lone", DocxWriter.escapeXml(withSurrogates))
    }

    @Test
    fun docxWriter_sanitizeDocxFileNameAndDefaultStem_handlesExtensionsIllegalCharsAndFallback() {
        val ts = "20261204_103000"
        assertEquals("Kontrak 2026", DocxWriter.defaultDocxStem("Kontrak 2026.pdf", ts))
        assertEquals("Kontrak 2026", DocxWriter.defaultDocxStem("Kontrak 2026.DOCX", ts))
        assertEquals("Nota", DocxWriter.defaultDocxStem("Nota.pdf.docx", ts))
        assertEquals("Surat_Resmi", DocxWriter.defaultDocxStem("Surat/Resmi:*.pdf", ts))
        assertEquals("LokaScan_$ts", DocxWriter.defaultDocxStem("   ", ts))
        assertEquals("LokaScan_$ts", DocxWriter.defaultDocxStem("///:::.docx", ts))

        assertEquals("Kontrak 2026.docx", DocxWriter.sanitizeDocxFileName("Kontrak 2026", ts))
        assertEquals("Kontrak 2026.docx", DocxWriter.sanitizeDocxFileName("Kontrak 2026.docx", ts))
        assertEquals("Kontrak 2026.docx", DocxWriter.sanitizeDocxFileName("Kontrak 2026.PDF", ts))
        assertEquals("LokaScan_$ts.docx", DocxWriter.sanitizeDocxFileName("", ts))

        val longName = "d".repeat(150)
        assertEquals("${"d".repeat(100)}.docx", DocxWriter.sanitizeDocxFileName(longName, ts))
    }

    @Test
    fun docxWriter_writePagesToDocx_buildsValidOoxmlZipWithPageBreaksAndEmptySafety() {
        fun readZipEntries(pages: List<String>): Map<String, String> {
            val out = ByteArrayOutputStream()
            DocxWriter.writePagesToDocx(pages, out)
            val entries = linkedMapOf<String, String>()
            ZipInputStream(ByteArrayInputStream(out.toByteArray()), StandardCharsets.UTF_8).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries[entry.name] = zip.readBytes().toString(StandardCharsets.UTF_8)
                    zip.closeEntry()
                }
            }
            return entries
        }

        val multiPageEntries = readZipEntries(
            listOf(
                "Baris 1 & <judul>\r\nBaris 2 \"kutip\"",
                "Halaman 2 'selesai'\u0000",
            ),
        )
        assertEquals(
            setOf(
                "[Content_Types].xml",
                "_rels/.rels",
                "word/_rels/document.xml.rels",
                "word/styles.xml",
                "word/document.xml",
            ),
            multiPageEntries.keys,
        )
        val docXml = multiPageEntries.getValue("word/document.xml")
        assertTrue(docXml.contains("Baris 1 &amp; &lt;judul&gt;"))
        assertTrue(docXml.contains("Baris 2 &quot;kutip&quot;"))
        assertTrue(docXml.contains("""<w:br w:type="page"/>"""))
        assertTrue(docXml.contains("Halaman 2 &apos;selesai&apos;"))
        assertFalse(docXml.contains('\u0000'))
        assertTrue(docXml.contains("<w:sectPr>"))

        val emptyEntries = readZipEntries(emptyList())
        assertEquals(5, emptyEntries.size)
        val emptyDocXml = emptyEntries.getValue("word/document.xml")
        assertTrue(emptyDocXml.contains("<w:p/>"))
        assertTrue(emptyDocXml.contains("<w:sectPr>"))
        assertFalse(emptyDocXml.contains("""<w:br w:type="page"/>"""))
    }

    @Test
    fun decodeRecentExports_preservesLegacy5FieldPdfRowsAndRoundTripsDocxMimeType() {
        // Legacy 5-field row (no mimeType column) decodes cleanly as MIME_PDF
        val legacyRow = "content%3A%2F%2Fdocs%2Flegacy\tLaporan.pdf\tDocuments%2FLokaScan\t3\t1764800000000"
        val legacyDecoded = decodeRecentExports(legacyRow)
        assertEquals(1, legacyDecoded.size)
        assertEquals(
            RecentExport(
                uri = "content://docs/legacy",
                fileName = "Laporan.pdf",
                locationLabel = DEFAULT_SAVE_LOCATION_LABEL,
                pageCount = 3,
                savedAtMillis = 1_764_800_000_000L,
                mimeType = MIME_PDF,
            ),
            legacyDecoded.first(),
        )

        // Blank 6th field also defaults to MIME_PDF
        val blankMimeRow = "$legacyRow\t   "
        assertEquals(MIME_PDF, decodeRecentExports(blankMimeRow).first().mimeType)

        // 6-field round-trip with both MIME_DOCX and MIME_PDF
        val mixed = listOf(
            RecentExport(
                uri = "content://docs/word/1",
                fileName = "Kontrak.docx",
                locationLabel = DEFAULT_SAVE_LOCATION_LABEL,
                pageCount = 5,
                savedAtMillis = 1_764_800_200_000L,
                mimeType = MIME_DOCX,
            ),
            RecentExport(
                uri = "content://docs/pdf/2",
                fileName = "Scan.pdf",
                locationLabel = "Documents/Arsip",
                pageCount = 2,
                savedAtMillis = 1_764_800_100_000L,
                mimeType = MIME_PDF,
            ),
        )
        assertEquals(mixed, decodeRecentExports(encodeRecentExports(mixed)))
    }

    @Test
    fun homeFeatures_encodeDecodeAddRemoveAndMove() {
        assertEquals(15, HomeFeature.entries.size)
        assertEquals(MAX_HOME_FEATURES, DEFAULT_HOME_FEATURES.size)
        assertEquals(8, DEFAULT_HOME_FEATURES.size)
        assertFalse(HomeFeature.PROTECT_PDF in DEFAULT_HOME_FEATURES)
        assertFalse(HomeFeature.SIGN_PDF in DEFAULT_HOME_FEATURES)
        assertFalse(HomeFeature.UNLOCK_PDF in DEFAULT_HOME_FEATURES)
        assertFalse(HomeFeature.SPLIT_PDF in DEFAULT_HOME_FEATURES)
        assertFalse(HomeFeature.REDACT_PDF in DEFAULT_HOME_FEATURES)
        assertFalse(HomeFeature.SANITIZE_PDF in DEFAULT_HOME_FEATURES)
        assertFalse(HomeFeature.PAGE_NUMBERS_PDF in DEFAULT_HOME_FEATURES)
        assertEquals(HomeFeature.PROTECT_PDF, HomeFeature.fromKey("protect_pdf"))
        assertEquals(HomeFeature.SIGN_PDF, HomeFeature.fromKey(" SIGN_PDF "))
        assertEquals(HomeFeature.UNLOCK_PDF, HomeFeature.fromKey("unlock_pdf"))
        assertEquals(HomeFeature.SPLIT_PDF, HomeFeature.fromKey("split_pdf"))
        assertEquals(HomeFeature.REDACT_PDF, HomeFeature.fromKey("redact_pdf"))
        assertEquals(HomeFeature.SANITIZE_PDF, HomeFeature.fromKey("sanitize_pdf"))
        assertEquals(HomeFeature.PAGE_NUMBERS_PDF, HomeFeature.fromKey("page_numbers_pdf"))

        assertEquals(DEFAULT_HOME_FEATURES, decodeHomeFeatures(null))
        assertEquals(DEFAULT_HOME_FEATURES, decodeHomeFeatures("   "))
        assertEquals(DEFAULT_HOME_FEATURES, decodeHomeFeatures("unknown_key"))
        assertTrue(decodeHomeFeatures(encodeHomeFeatures(emptyList())).isEmpty())

        val subset = listOf(
            HomeFeature.COMPRESS_PDF,
            HomeFeature.PROTECT_PDF,
            HomeFeature.SIGN_PDF,
        )
        assertEquals(subset, decodeHomeFeatures(encodeHomeFeatures(subset)))
        assertEquals(
            listOf(HomeFeature.WATERMARK, HomeFeature.PROTECT_PDF, HomeFeature.SIGN_PDF),
            decodeHomeFeatures("watermark,bad_key,protect_pdf,sign_pdf,protect_pdf"),
        )

        val added = addHomeFeature(subset, HomeFeature.PDF_TO_WORD)
        assertEquals(subset + HomeFeature.PDF_TO_WORD, added)
        assertSame(added, addHomeFeature(added, HomeFeature.PROTECT_PDF))
        assertSame(added, addHomeFeature(added, HomeFeature.ID_CARD, maxItems = added.size))

        val movedUp = moveHomeFeature(added, HomeFeature.SIGN_PDF, -1)
        assertEquals(
            listOf(
                HomeFeature.COMPRESS_PDF,
                HomeFeature.SIGN_PDF,
                HomeFeature.PROTECT_PDF,
                HomeFeature.PDF_TO_WORD,
            ),
            movedUp,
        )
        assertSame(movedUp, moveHomeFeature(movedUp, HomeFeature.COMPRESS_PDF, -1))
        assertSame(movedUp, moveHomeFeature(movedUp, HomeFeature.PDF_TO_WORD, 1))

        val removed = removeHomeFeature(movedUp, HomeFeature.PROTECT_PDF)
        assertEquals(
            listOf(HomeFeature.COMPRESS_PDF, HomeFeature.SIGN_PDF, HomeFeature.PDF_TO_WORD),
            removed,
        )

        val reordered = reorderHomeFeature(removed, fromIndex = 2, toIndex = 0)
        assertEquals(
            listOf(HomeFeature.PDF_TO_WORD, HomeFeature.COMPRESS_PDF, HomeFeature.SIGN_PDF),
            reordered,
        )
        assertSame(reordered, reorderHomeFeature(reordered, fromIndex = 1, toIndex = 1))

        val insertedAtMiddle = insertHomeFeatureAt(reordered, HomeFeature.ID_CARD, targetIndex = 1)
        assertEquals(
            listOf(
                HomeFeature.PDF_TO_WORD,
                HomeFeature.ID_CARD,
                HomeFeature.COMPRESS_PDF,
                HomeFeature.SIGN_PDF,
            ),
            insertedAtMiddle,
        )
        assertSame(
            insertedAtMiddle,
            insertHomeFeatureAt(insertedAtMiddle, HomeFeature.WATERMARK, targetIndex = 0, maxItems = insertedAtMiddle.size),
        )

        val resolvedAvailable = resolveAvailableFeatures(
            pinned = DEFAULT_HOME_FEATURES,
            savedOrder = listOf(HomeFeature.SPLIT_PDF, HomeFeature.UNLOCK_PDF, HomeFeature.WATERMARK),
        )
        assertEquals(
            listOf(
                HomeFeature.SPLIT_PDF,
                HomeFeature.UNLOCK_PDF,
                HomeFeature.PROTECT_PDF,
                HomeFeature.SIGN_PDF,
                HomeFeature.REDACT_PDF,
                HomeFeature.SANITIZE_PDF,
                HomeFeature.PAGE_NUMBERS_PDF,
            ),
            resolvedAvailable,
        )
        assertEquals(
            listOf(HomeFeature.SPLIT_PDF, HomeFeature.UNLOCK_PDF),
            decodeFeatureOrder(encodeFeatureOrder(listOf(HomeFeature.SPLIT_PDF, HomeFeature.UNLOCK_PDF, HomeFeature.SPLIT_PDF))),
        )
    }

    @Test
    fun replaceHomeFeatureAt_swapsTargetSlotAndGuardsEdgeCases() {
        val fullHome = DEFAULT_HOME_FEATURES
        assertEquals(MAX_HOME_FEATURES, fullHome.size)

        val swappedMiddle = replaceHomeFeatureAt(
            existing = fullHome,
            feature = HomeFeature.SIGN_PDF,
            targetIndex = 2,
        )
        assertEquals(MAX_HOME_FEATURES, swappedMiddle.size)
        assertEquals(HomeFeature.SIGN_PDF, swappedMiddle[2])
        assertFalse(fullHome[2] in swappedMiddle)
        assertEquals(fullHome[0], swappedMiddle[0])
        assertEquals(fullHome[1], swappedMiddle[1])
        assertEquals(fullHome.drop(3), swappedMiddle.drop(3))

        val swappedFirst = replaceHomeFeatureAt(fullHome, HomeFeature.SPLIT_PDF, targetIndex = 0)
        assertEquals(HomeFeature.SPLIT_PDF, swappedFirst.first())
        assertEquals(fullHome.drop(1), swappedFirst.drop(1))

        val swappedLast = replaceHomeFeatureAt(fullHome, HomeFeature.UNLOCK_PDF, targetIndex = fullHome.lastIndex)
        assertEquals(HomeFeature.UNLOCK_PDF, swappedLast.last())
        assertEquals(fullHome.dropLast(1), swappedLast.dropLast(1))

        val partial = listOf(HomeFeature.WATERMARK, HomeFeature.ID_CARD)
        val swappedPartial = replaceHomeFeatureAt(partial, HomeFeature.PROTECT_PDF, targetIndex = 1)
        assertEquals(listOf(HomeFeature.WATERMARK, HomeFeature.PROTECT_PDF), swappedPartial)

        // Already pinned feature, out-of-bounds target, empty list, or invalid maxItems return original list
        assertSame(fullHome, replaceHomeFeatureAt(fullHome, fullHome[0], targetIndex = 3))
        assertSame(fullHome, replaceHomeFeatureAt(fullHome, HomeFeature.SIGN_PDF, targetIndex = -1))
        assertSame(fullHome, replaceHomeFeatureAt(fullHome, HomeFeature.SIGN_PDF, targetIndex = fullHome.size))
        assertSame(fullHome, replaceHomeFeatureAt(fullHome, HomeFeature.SIGN_PDF, targetIndex = 2, maxItems = 0))
        assertSame(fullHome, replaceHomeFeatureAt(fullHome, HomeFeature.SIGN_PDF, targetIndex = 2, maxItems = 2))
        val empty = emptyList<HomeFeature>()
        assertSame(empty, replaceHomeFeatureAt(empty, HomeFeature.SIGN_PDF, targetIndex = 0))
    }

    @Test
    fun defaultProtectedAndSignedPdfNames_sanitizeStripPdfSuffixTruncateAndFallback() {
        val ts = "20261205_093000"

        assertEquals("Kontrak 2026_protected", defaultProtectedPdfName("Kontrak 2026.pdf", ts))
        assertEquals("Nota_protected", defaultProtectedPdfName("Nota.PDF.pdf", ts))
        assertEquals("Surat_Resmi_protected", defaultProtectedPdfName("Surat/Resmi:*.pdf", ts))
        assertEquals("LokaScan_${ts}_protected", defaultProtectedPdfName("", ts))
        assertEquals("LokaScan_${ts}_protected", defaultProtectedPdfName("///:::.pdf", ts))
        val longProtected = defaultProtectedPdfName("p".repeat(150), ts)
        assertTrue(longProtected.endsWith("_protected"))
        assertEquals(100, longProtected.length)

        assertEquals("Perjanjian 2026_signed", defaultSignedPdfName("Perjanjian 2026.pdf", ts))
        assertEquals("Draft_signed", defaultSignedPdfName("Draft.PDF.pdf", ts))
        assertEquals("A_B_C_signed", defaultSignedPdfName("""A\B:C?.pdf""", ts))
        assertEquals("LokaScan_${ts}_signed", defaultSignedPdfName("   ", ts))
        assertEquals("LokaScan_${ts}_signed", defaultSignedPdfName("....pdf", ts))
        val longSigned = defaultSignedPdfName("s".repeat(150), ts)
        assertTrue(longSigned.endsWith("_signed"))
        assertEquals(100, longSigned.length)
    }

    @Test
    fun calculateSignaturePdfRect_invertsYAxisClampsBoundsAndGuardsInvalidInputs() {
        val pageW = 595f
        val pageH = 842f

        // Centered signature on portrait A4
        val center = calculateSignaturePdfRect(
            pageWidthPt = pageW,
            pageHeightPt = pageH,
            sigAspectRatio = 2.5f,
            centerXFraction = 0.5f,
            centerYFraction = 0.5f,
            widthFraction = 0.28f,
        )
        assertEquals(4, center.size)
        val expectedW = pageW * 0.28f
        val expectedH = expectedW / 2.5f
        assertEquals(expectedW, center[2], 0.01f)
        assertEquals(expectedH, center[3], 0.01f)
        assertEquals(pageW * 0.5f - expectedW / 2f, center[0], 0.01f)
        assertEquals(pageH * 0.5f - expectedH / 2f, center[1], 0.01f)

        // Top-down UI centerYFraction inverts to bottom-up PDF Y
        val nearTop = calculateSignaturePdfRect(pageW, pageH, 2.5f, 0.5f, 0.15f, 0.25f)
        val nearBottom = calculateSignaturePdfRect(pageW, pageH, 2.5f, 0.5f, 0.85f, 0.25f)
        assertTrue(nearTop[1] > nearBottom[1])
        assertEquals(pageH * 0.85f - nearTop[3] / 2f, nearTop[1], 0.01f)
        assertEquals(pageH * 0.15f - nearBottom[3] / 2f, nearBottom[1], 0.01f)

        // Extreme coordinates clamp strictly inside [0..pageW] x [0..pageH]
        val topLeft = calculateSignaturePdfRect(pageW, pageH, 2.5f, -0.5f, -0.5f, 0.28f)
        assertEquals(0f, topLeft[0], 0.001f)
        assertEquals(pageH - topLeft[3], topLeft[1], 0.01f)

        val bottomRight = calculateSignaturePdfRect(pageW, pageH, 2.5f, 1.5f, 1.5f, 0.28f)
        assertEquals(pageW - bottomRight[2], bottomRight[0], 0.01f)
        assertEquals(0f, bottomRight[1], 0.001f)

        // Tall signature whose height would exceed page height scales down preserving aspect ratio
        val tall = calculateSignaturePdfRect(
            pageWidthPt = 500f,
            pageHeightPt = 200f,
            sigAspectRatio = 0.5f,
            centerXFraction = 0.5f,
            centerYFraction = 0.5f,
            widthFraction = 0.5f,
        )
        assertEquals(100f, tall[2], 0.01f)
        assertEquals(200f, tall[3], 0.01f)
        assertEquals(200f, tall[0], 0.01f)
        assertEquals(0f, tall[1], 0.01f)

        // Width fraction clamps to [0.05f, 1.0f]
        val tinyWidth = calculateSignaturePdfRect(pageW, pageH, 2.5f, 0.5f, 0.5f, 0.001f)
        assertEquals(pageW * 0.05f, tinyWidth[2], 0.01f)
        val hugeWidth = calculateSignaturePdfRect(pageW, pageH, 2.5f, 0.5f, 0.5f, 4.0f)
        assertEquals(pageW, hugeWidth[2], 0.01f)

        // Invalid page dimensions return zero rect safely
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), calculateSignaturePdfRect(0f, pageH, 2.5f, 0.5f, 0.5f, 0.28f), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), calculateSignaturePdfRect(pageW, -10f, 2.5f, 0.5f, 0.5f, 0.28f), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), calculateSignaturePdfRect(Float.NaN, pageH, 2.5f, 0.5f, 0.5f, 0.28f), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), calculateSignaturePdfRect(pageW, Float.POSITIVE_INFINITY, 2.5f, 0.5f, 0.5f, 0.28f), 0f)

        // Invalid aspect ratio & non-finite fractions fall back cleanly to valid finite rect
        val fallbackAspect = calculateSignaturePdfRect(pageW, pageH, 0f, Float.NaN, Float.POSITIVE_INFINITY, Float.NaN)
        assertTrue(fallbackAspect.all { it.isFinite() })
        assertEquals(pageW * 0.28f, fallbackAspect[2], 0.01f)
        assertEquals((pageW * 0.28f) / 2.5f, fallbackAspect[3], 0.01f)
        assertTrue(fallbackAspect[0] >= 0f && fallbackAspect[0] + fallbackAspect[2] <= pageW + 0.01f)
        assertTrue(fallbackAspect[1] >= 0f && fallbackAspect[1] + fallbackAspect[3] <= pageH + 0.01f)
    }

    @Test
    fun busyTaskKind_protectAndSignCancelCleanly() {
        val cancellingProtect = applyCancelActiveTaskState(
            state = ScanUiState(busyTaskKind = BusyTaskKind.PROTECTING_PDF),
            cancelledMessage = "Cancelled",
            nextMessageId = 11L,
        )
        assertEquals(BusyTaskKind.NONE, cancellingProtect.busyTaskKind)

        val cancellingSign = applyCancelActiveTaskState(
            state = ScanUiState(busyTaskKind = BusyTaskKind.SIGNING_PDF, isSavingPdf = true),
            cancelledMessage = "Cancelled",
            nextMessageId = 12L,
        )
        assertEquals(BusyTaskKind.NONE, cancellingSign.busyTaskKind)
        assertFalse(cancellingSign.isSavingPdf)
    }

    @Test
    fun filterRecentExports_matchesFilenameOrLocationCaseInsensitively() {
        val items = listOf(
            RecentExport(
                uri = "content://docs/1",
                fileName = "Invoice_Nov_2026.pdf",
                locationLabel = "Documents/LokaScan",
                pageCount = 2,
                savedAtMillis = 1000L,
            ),
            RecentExport(
                uri = "content://docs/2",
                fileName = "Notulen_Rapat.docx",
                locationLabel = "Documents/Kantor",
                pageCount = 4,
                savedAtMillis = 2000L,
                mimeType = MIME_DOCX,
            ),
        )

        assertEquals(items, filterRecentExports(items, ""))
        assertEquals(items, filterRecentExports(items, "   "))
        assertEquals(listOf(items[0]), filterRecentExports(items, "invoice"))
        assertEquals(listOf(items[1]), filterRecentExports(items, "KANTOR"))
        assertEquals(listOf(items[1]), filterRecentExports(items, ".docx"))
        assertTrue(filterRecentExports(items, "tidak_ada").isEmpty())
    }

    @Test
    fun isStaleCacheFile_checksAgeBoundarySafely() {
        val now = 100_000L
        val maxAge = 10_000L
        assertFalse(isStaleCacheFile(lastModifiedMillis = 0L, nowMillis = now, maxAgeMillis = maxAge))
        assertFalse(isStaleCacheFile(lastModifiedMillis = now - maxAge, nowMillis = now, maxAgeMillis = maxAge))
        assertFalse(isStaleCacheFile(lastModifiedMillis = now - 5_000L, nowMillis = now, maxAgeMillis = maxAge))
        assertTrue(isStaleCacheFile(lastModifiedMillis = now - maxAge - 1L, nowMillis = now, maxAgeMillis = maxAge))
        assertFalse(isStaleCacheFile(lastModifiedMillis = now + 5_000L, nowMillis = now, maxAgeMillis = maxAge))
    }

    @Test
    fun parsePageRanges_parsesValidDeduplicatesAndRejectsInvalid() {
        assertEquals(listOf(0, 1, 2, 4, 7, 8, 9), parsePageRanges("1-3, 5, 8-10", 12))
        assertEquals(listOf(2, 0, 1), parsePageRanges("3, 1-3", 5))
        assertEquals(listOf(0), parsePageRanges(" 1 ", 1))

        assertNull(parsePageRanges("", 5))
        assertNull(parsePageRanges("   ", 5))
        assertNull(parsePageRanges("0", 5))
        assertNull(parsePageRanges("6", 5))
        assertNull(parsePageRanges("4-2", 5))
        assertNull(parsePageRanges("1-2-3", 5))
        assertNull(parsePageRanges("1,,3", 5))
        assertNull(parsePageRanges("abc", 5))
        assertNull(parsePageRanges("1", 0))
    }

    @Test
    fun v160Helpers_paperDimensionsUnlockSplitNamesInkAndCopyGuard() {
        assertEquals(
            "Slip_Gaji_unlocked",
            defaultUnlockedPdfName("Slip_Gaji.pdf", "20261206_100000"),
        )
        assertEquals(
            "Laporan_split",
            defaultSplitPdfName("Laporan.PDF", "20261206_100000"),
        )
        assertEquals(SignatureInkColor.BLACK, SignatureInkColor.fromKey(null))
        assertEquals(SignatureInkColor.BLUE, SignatureInkColor.fromKey("BLUE"))

        val (a4W, a4H) = PageImageProcessor.resolvePaperDimensions(
            paperSize = PdfPaperSize.A4,
            quality = PdfQuality.STANDARD,
            bitmapWidth = 1000,
            bitmapHeight = 1400,
        )
        assertEquals(PdfQuality.STANDARD.shortSidePx, a4W)
        assertEquals(PdfQuality.STANDARD.longSidePx, a4H)

        val (f4W, f4H) = PageImageProcessor.resolvePaperDimensions(
            paperSize = PdfPaperSize.F4,
            quality = PdfQuality.STANDARD,
            bitmapWidth = 1000,
            bitmapHeight = 1400,
        )
        assertEquals(PdfQuality.STANDARD.shortSidePx, f4W)
        assertTrue(f4H > a4H)

        val (fitW, fitH) = PageImageProcessor.resolvePaperDimensions(
            paperSize = PdfPaperSize.FIT_IMAGE,
            quality = PdfQuality.STANDARD,
            bitmapWidth = 910,
            bitmapHeight = 620,
        )
        assertEquals(910, fitW)
        assertEquals(620, fitH)

        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
                paperSize = PdfPaperSize.F4,
                searchablePdf = false,
            ),
        )
        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
                paperSize = PdfPaperSize.A4,
                searchablePdf = true,
            ),
        )
        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
                hasPageNumbers = true,
            ),
        )
        assertFalse(
            shouldCopySourcePdf(
                hasPages = true,
                hasSourcePdf = true,
                quality = PdfQuality.STANDARD,
                hasEdits = false,
                layoutMode = PdfLayoutMode.STANDARD,
                watermarkText = "",
                hasManualAdjustments = true,
            ),
        )
    }

    @Test
    fun serializeAndDeserializePageAdjustments_roundTripsNonDefaultAndSkipsInvalid() {
        val original = mapOf(
            1L to PageAdjustments.DEFAULT,
            2L to PageAdjustments(
                brightness = 0.25f,
                contrast = 1.35f,
                cropRect = PageCropRect(0.1f, 0.15f, 0.9f, 0.85f),
            ),
        )
        val encoded = serializePageAdjustments(original)
        assertEquals(1, encoded.size)

        val decoded = deserializePageAdjustments(encoded + listOf("malformed", "x|0|1|0|0|1|1"))
        assertEquals(1, decoded.size)
        val restored = decoded[2L]
        assertNotNull(restored)
        assertEquals(0.25f, restored!!.brightness, 1e-4f)
        assertEquals(1.35f, restored.contrast, 1e-4f)
        assertEquals(0.1f, restored.cropRect.left, 1e-4f)
        assertEquals(0.15f, restored.cropRect.top, 1e-4f)
        assertEquals(0.9f, restored.cropRect.right, 1e-4f)
        assertEquals(0.85f, restored.cropRect.bottom, 1e-4f)
    }
}
