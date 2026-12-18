package com.local.lokascan

import android.media.ExifInterface
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfEngineFeaturesTest {

    @Test
    fun metadataSummaryAndSanitize_clearsStandardCustomAndXmpMetadataLosslessly() {
        val doc = PDDocument()
        try {
            doc.addPage(PDPage(PDRectangle.A4))
            val info = doc.documentInformation
            info.title = "Laporan Rahasia"
            info.author = "Budi Santoso"
            info.subject = "Keuangan Q4"
            info.keywords = "internal, pajak"
            info.creator = "LokaScan"
            info.producer = "PDFBox"
            info.trapped = "False"
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(2026, Calendar.DECEMBER, 18, 9, 30, 0)
            }
            info.creationDate = cal
            info.modificationDate = cal
            info.setCustomMetadataValue("CompanyDept", "Finance-ID")

            val xmpBytes = "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"></x:xmpmeta>"
                .toByteArray(StandardCharsets.UTF_8)
            doc.documentCatalog.metadata = PDMetadata(doc).apply {
                importXMPMetadata(xmpBytes)
            }

            val before = PdfToolsEngine.extractDocumentMetadataSummary(doc)
            assertEquals("Laporan Rahasia", before["Title"])
            assertEquals("Budi Santoso", before["Author"])
            assertEquals("Keuangan Q4", before["Subject"])
            assertEquals("internal, pajak", before["Keywords"])
            assertEquals("LokaScan", before["Creator"])
            assertEquals("PDFBox", before["Producer"])
            assertEquals("False", before["Trapped"])
            assertNotNull(before["CreationDate"])
            assertNotNull(before["ModDate"])
            assertEquals("Finance-ID", before["CompanyDept"])
            assertEquals("Embedded XMP", before["XMP"])

            PdfToolsEngine.stripDocumentMetadata(doc)
            assertTrue(PdfToolsEngine.extractDocumentMetadataSummary(doc).isEmpty())

            val out = ByteArrayOutputStream()
            doc.save(out)
            PDDocument.load(out.toByteArray()).use { reloaded ->
                assertEquals(1, reloaded.numberOfPages)
                val after = PdfToolsEngine.extractDocumentMetadataSummary(reloaded)
                assertTrue("Expected empty metadata after reload, got $after", after.isEmpty())
                assertNull(reloaded.documentCatalog.metadata)
            }
        } finally {
            doc.close()
        }
    }

    @Test
    fun pageNumberFormattingAndCoordinates_alignsAllPositionsAndClampsSafely() {
        assertEquals("1", formatPdfPageNumberLabel(1, 5, PdfPageNumberFormat.NUMBER_ONLY))
        assertEquals("3", formatPdfPageNumberLabel(3, 5, PdfPageNumberFormat.NUMBER_ONLY))
        assertEquals("1 / 5", formatPdfPageNumberLabel(1, 5, PdfPageNumberFormat.PAGE_OF_TOTAL))
        assertEquals("5 / 5", formatPdfPageNumberLabel(5, 5, PdfPageNumberFormat.PAGE_OF_TOTAL))
        // Guards invalid 0/negative or page > total
        assertEquals("1 / 1", formatPdfPageNumberLabel(0, 0, PdfPageNumberFormat.PAGE_OF_TOTAL))
        assertEquals("4 / 4", formatPdfPageNumberLabel(4, 2, PdfPageNumberFormat.PAGE_OF_TOTAL))

        val pageW = 595f
        val pageH = 842f
        val textW = 30f
        val (leftX, leftY) = calculatePdfPageNumberPosition(
            pageWidthPt = pageW,
            pageHeightPt = pageH,
            textWidthPt = textW,
            position = PdfPageNumberPosition.BOTTOM_LEFT,
        )
        val (centerX, centerY) = calculatePdfPageNumberPosition(
            pageWidthPt = pageW,
            pageHeightPt = pageH,
            textWidthPt = textW,
            position = PdfPageNumberPosition.BOTTOM_CENTER,
        )
        val (rightX, rightY) = calculatePdfPageNumberPosition(
            pageWidthPt = pageW,
            pageHeightPt = pageH,
            textWidthPt = textW,
            position = PdfPageNumberPosition.BOTTOM_RIGHT,
        )

        assertTrue(leftX < centerX)
        assertTrue(centerX < rightX)
        assertEquals((pageW - textW) / 2f, centerX, 0.01f)
        assertEquals(leftY, centerY, 0.01f)
        assertEquals(centerY, rightY, 0.01f)
        assertTrue(rightX + textW < pageW)
        assertTrue(centerY in 14f..34f)

        // Invalid dimensions return (0, 0) safely
        assertEquals(0f to 0f, calculatePdfPageNumberPosition(0f, pageH, textW, PdfPageNumberPosition.BOTTOM_CENTER))
        assertEquals(0f to 0f, calculatePdfPageNumberPosition(Float.NaN, pageH, textW, PdfPageNumberPosition.BOTTOM_RIGHT))
    }

    @Test
    fun redactionRectNormalizationAndPixels_clampsReordersAndRejectsDegenerate() {
        // Reversed coordinates and out-of-range values normalize cleanly
        val reversed = normalizeRedactionRect(
            PdfRedactionRect(pageIndex = 0, left = 0.8f, top = 1.2f, right = -0.1f, bottom = 0.25f),
        )
        assertNotNull(reversed)
        assertEquals(0, reversed!!.pageIndex)
        assertEquals(0f, reversed.left, 0.0001f)
        assertEquals(0.25f, reversed.top, 0.0001f)
        assertEquals(0.8f, reversed.right, 0.0001f)
        assertEquals(1f, reversed.bottom, 0.0001f)

        // Invalid pageIndex, NaN/Infinity, or zero-area return null
        assertNull(normalizeRedactionRect(PdfRedactionRect(-1, 0.1f, 0.1f, 0.5f, 0.5f)))
        assertNull(normalizeRedactionRect(PdfRedactionRect(0, Float.NaN, 0.1f, 0.5f, 0.5f)))
        assertNull(normalizeRedactionRect(PdfRedactionRect(0, 0.2f, 0.2f, 0.2f, 0.5f)))
        assertNull(normalizeRedactionRect(PdfRedactionRect(0, 0.2f, 0.2f, 0.2005f, 0.5f)))

        // Pixel conversion stays inside bitmap bounds and guarantees at least 1px coverage
        val pixels = calculateRedactionPixelRect(
            rect = PdfRedactionRect(0, 0.1f, 0.2f, 0.5f, 0.6f),
            bitmapWidth = 1000,
            bitmapHeight = 2000,
        )
        assertNotNull(pixels)
        assertEquals(100, pixels!![0])
        assertEquals(400, pixels[1])
        assertEquals(500, pixels[2])
        assertEquals(1200, pixels[3])

        assertNull(calculateRedactionPixelRect(PdfRedactionRect(0, 0.1f, 0.2f, 0.5f, 0.6f), 0, 1000))
    }

    @Test
    fun fillAndSignHelpers_handlesCheckmarksWinAnsiSanitizationAndCoordinates() {
        assertTrue(isCheckmarkOnlyText("\u2713"))
        assertTrue(isCheckmarkOnlyText("  \u2714  "))
        assertTrue(isCheckmarkOnlyText("\u2611"))
        assertTrue(isCheckmarkOnlyText("\u2705"))
        assertFalse(isCheckmarkOnlyText("\u2713 Lunas"))
        assertFalse(isCheckmarkOnlyText("Lunas"))
        assertFalse(isCheckmarkOnlyText("   "))

        assertEquals("Disetujui v", sanitizePdfWinAnsiText("Disetujui \u2713"))
        assertEquals("Rp 50.000 - Lunas", sanitizePdfWinAnsiText("Rp 50.000 \u2014 Lunas"))
        assertEquals("'Kutipan' \"Resmi\"...", sanitizePdfWinAnsiText("\u2018Kutipan\u2019 \u201CResmi\u201D\u2026"))
        assertEquals("Halo Dunia", sanitizePdfWinAnsiText("Halo\n\tDunia \uD83D\uDE00"))
        assertEquals("", sanitizePdfWinAnsiText("\uD83D\uDE00\uD83D\uDD25"))

        // Text position inverts top-down normalizedY to bottom-up PDF Y and clamps inside bounds
        val (topX, topY) = calculateTextAnnotationPosition(595f, 842f, 80f, 14f, 0.5f, 0.15f)
        val (botX, botY) = calculateTextAnnotationPosition(595f, 842f, 80f, 14f, 0.5f, 0.85f)
        assertEquals(topX, botX, 0.01f)
        assertTrue(topY > botY)

        val (clampedX, clampedY) = calculateTextAnnotationPosition(595f, 842f, 80f, 14f, 2.0f, -1.0f)
        assertEquals(595f - 80f, clampedX, 0.01f)
        assertTrue(clampedY <= 842f)

        val checkBox = calculateCheckmarkPdfBox(595f, 842f, 0.5f, 0.5f, 16f)
        assertEquals(3, checkBox.size)
        assertTrue(checkBox[2] > 16f)
        assertTrue(checkBox[0] >= 0f && checkBox[0] + checkBox[2] <= 595f)
        assertTrue(checkBox[1] >= 0f && checkBox[1] + checkBox[2] <= 842f)
    }

    @Test
    fun documentStamping_vectorCheckmarksAcrossRotationsNeverRequireFontResources() {
        val doc = PDDocument()
        try {
            val rotations = listOf(0, 90, 180, 270)
            for (rot in rotations) {
                doc.addPage(PDPage(PDRectangle.A4).apply { rotation = rot })
            }

            // Pure checkmark stamps draw vector strokes directly without WinAnsi font encoding
            val stampedAnnotations = PdfToolsEngine.stampTextAnnotationsOnDocument(
                doc = doc,
                textAnnotations = listOf(
                    PdfTextAnnotation(0, "\u2713", 0.25f, 0.30f, fontSizePt = 16f, isBlueInk = true),
                    PdfTextAnnotation(1, "\u2714", 0.70f, 0.80f, fontSizePt = 12f, isBlueInk = false),
                    PdfTextAnnotation(2, "\u2611", 0.50f, 0.50f, fontSizePt = 18f, isBlueInk = true),
                    PdfTextAnnotation(3, "\u2705", 0.10f, 0.10f, fontSizePt = 14f, isBlueInk = false),
                    PdfTextAnnotation(3, "   ", 0.50f, 0.50f),
                    PdfTextAnnotation(99, "\u2713", 0.50f, 0.50f),
                ),
            )
            assertEquals(4, stampedAnnotations)

            val out = ByteArrayOutputStream()
            doc.save(out)
            assertTrue(out.size() > 0)
            PDDocument.load(out.toByteArray()).use { reloaded ->
                assertEquals(4, reloaded.numberOfPages)
                for (i in 0 until 4) {
                    assertTrue(
                        "Expected non-empty content stream on page $i",
                        reloaded.getPage(i).hasContents(),
                    )
                }
            }
        } finally {
            doc.close()
        }
    }

    @Test
    fun defaultFeatureFileNamesAndExifRotation_behaveConsistently() {
        val ts = "20261218_090000"
        assertEquals("Kontrak_sanitized", defaultSanitizedPdfName("Kontrak.pdf", ts))
        assertEquals("Laporan_numbered", defaultNumberedPdfName("Laporan.PDF", ts))
        assertEquals("KTP_redacted", defaultRedactedPdfName("KTP.pdf", ts))
        assertEquals("LokaScan_${ts}_sanitized", defaultSanitizedPdfName("   ", ts))

        assertEquals(0, OcrEngine.resolveExifRotationDegrees(ExifInterface.ORIENTATION_NORMAL))
        assertEquals(90, OcrEngine.resolveExifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180, OcrEngine.resolveExifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270, OcrEngine.resolveExifRotationDegrees(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(0, OcrEngine.resolveExifRotationDegrees(ExifInterface.ORIENTATION_UNDEFINED))
    }
}
