package com.local.lokascan

import org.junit.Assert.assertEquals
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
}
