package com.local.lokascan

import kotlin.math.roundToInt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageAdjustmentsTest {

    @Test
    fun pageCropRect_defaultsToFullFrame() {
        val full = PageCropRect()
        assertTrue(full.isFullFrame)
        assertEquals(1f, full.width, 1e-4f)
        assertEquals(1f, full.height, 1e-4f)
        assertEquals(full, full.normalized())
    }

    @Test
    fun pageCropRect_normalizesOutOfBoundsAndInvertedEdges() {
        val raw = PageCropRect(left = 0.8f, top = 1.4f, right = -0.2f, bottom = 0.25f)
        val norm = raw.normalized()

        assertEquals(0f, norm.left, 1e-4f)
        assertEquals(0.8f, norm.right, 1e-4f)
        assertEquals(0.25f, norm.top, 1e-4f)
        assertEquals(1f, norm.bottom, 1e-4f)
        assertFalse(norm.isFullFrame)
    }

    @Test
    fun pageCropRect_enforcesMinimumSizeInsideBounds() {
        val tinyNearOrigin = PageCropRect(left = 0.01f, top = 0.02f, right = 0.03f, bottom = 0.04f).normalized()
        assertTrue(tinyNearOrigin.width >= PageCropRect.MIN_CROP_SIZE - 1e-4f)
        assertTrue(tinyNearOrigin.height >= PageCropRect.MIN_CROP_SIZE - 1e-4f)
        assertTrue(tinyNearOrigin.left >= 0f && tinyNearOrigin.right <= 1f)
        assertTrue(tinyNearOrigin.top >= 0f && tinyNearOrigin.bottom <= 1f)

        val tinyNearBottomRight = PageCropRect(left = 0.98f, top = 0.97f, right = 0.99f, bottom = 1f).normalized()
        assertTrue(tinyNearBottomRight.width >= PageCropRect.MIN_CROP_SIZE - 1e-4f)
        assertTrue(tinyNearBottomRight.height >= PageCropRect.MIN_CROP_SIZE - 1e-4f)
        assertEquals(1f, tinyNearBottomRight.right, 1e-4f)
        assertEquals(1f, tinyNearBottomRight.bottom, 1e-4f)
        assertEquals(0.9f, tinyNearBottomRight.left, 1e-4f)
        assertEquals(0.9f, tinyNearBottomRight.top, 1e-4f)
    }

    @Test
    fun pageCropRect_handlesNonFiniteCoordinatesSafely() {
        val norm = PageCropRect(
            left = Float.NaN,
            top = Float.NEGATIVE_INFINITY,
            right = Float.POSITIVE_INFINITY,
            bottom = Float.NaN,
        ).normalized()
        assertTrue(norm.isFullFrame)
        assertEquals(0f, norm.left, 1e-4f)
        assertEquals(0f, norm.top, 1e-4f)
        assertEquals(1f, norm.right, 1e-4f)
        assertEquals(1f, norm.bottom, 1e-4f)
    }

    @Test
    fun pageCropRect_rotateClockwiseFourTimesRestoresOriginal() {
        val original = PageCropRect(left = 0.1f, top = 0.2f, right = 0.6f, bottom = 0.5f)
        val rot90 = original.rotateClockwise(90)
        assertEquals(0.5f, rot90.left, 1e-4f)
        assertEquals(0.1f, rot90.top, 1e-4f)
        assertEquals(0.8f, rot90.right, 1e-4f)
        assertEquals(0.6f, rot90.bottom, 1e-4f)

        val fullCircle = rot90.rotateClockwise(90).rotateClockwise(90).rotateClockwise(90)
        assertEquals(original.left, fullCircle.left, 1e-4f)
        assertEquals(original.top, fullCircle.top, 1e-4f)
        assertEquals(original.right, fullCircle.right, 1e-4f)
        assertEquals(original.bottom, fullCircle.bottom, 1e-4f)
    }

    @Test
    fun calculateCropPixelBounds_mapsNormalizedCropToExactPixels() {
        assertArrayEquals(
            intArrayOf(0, 0, 1000, 2000),
            PageImageProcessor.calculateCropPixelBounds(1000, 2000, PageCropRect.FULL),
        )
        assertArrayEquals(
            intArrayOf(100, 400, 800, 1500),
            PageImageProcessor.calculateCropPixelBounds(
                width = 1000,
                height = 2000,
                cropRect = PageCropRect(left = 0.1f, top = 0.2f, right = 0.8f, bottom = 0.75f),
            ),
        )
    }

    @Test
    fun pageAdjustments_normalizesRangesAndDefaultFlags() {
        assertTrue(PageAdjustments.DEFAULT.isDefault)
        assertTrue(PageAdjustments.DEFAULT.hasDefaultTone)
        assertNull(PageImageProcessor.adjustmentColorMatrixValues(PageAdjustments.DEFAULT))
        assertNull(PageImageProcessor.buildToneAdjustmentLut(PageAdjustments.DEFAULT))

        val clamped = PageAdjustments(
            brightness = 2.0f,
            contrast = 0.1f,
            cropRect = PageCropRect(0.1f, 0.1f, 0.9f, 0.9f),
        ).normalized()
        assertEquals(PageAdjustments.MAX_BRIGHTNESS, clamped.brightness, 1e-4f)
        assertEquals(PageAdjustments.MIN_CONTRAST, clamped.contrast, 1e-4f)
        assertFalse(clamped.hasDefaultTone)
        assertFalse(clamped.isDefault)
    }

    @Test
    fun adjustmentColorMatrix_appliesBrightnessAndContrastAroundMidGray() {
        val brighter = PageImageProcessor.adjustmentColorMatrixValues(
            PageAdjustments(brightness = 0.2f, contrast = 1f),
        )
        assertNotNull(brighter)
        assertEquals(20, brighter!!.size)
        assertEquals(1f, brighter[0], 1e-4f)
        assertEquals(51f, brighter[4], 1e-3f)
        assertEquals(179f, applyChannel(brighter, 128f), 1e-2f)

        val higherContrast = PageImageProcessor.adjustmentColorMatrixValues(
            PageAdjustments(brightness = 0f, contrast = 1.5f),
        )
        assertNotNull(higherContrast)
        // Mid-gray stays anchored at 128, darks get darker, lights get brighter
        assertEquals(128f, applyChannel(higherContrast!!, 128f), 1e-2f)
        assertTrue(applyChannel(higherContrast, 64f) < 64f)
        assertTrue(applyChannel(higherContrast, 192f) > 192f)
    }

    @Test
    fun combinedColorMatrix_matchesFilterWhenDefaultAndComposesWhenAdjusted() {
        val filterOnly = PageImageProcessor.filterColorMatrixValues(PageFilter.WARM_PAPER)
        val combinedDefault = PageImageProcessor.combinedColorMatrixValues(
            PageFilter.WARM_PAPER,
            PageAdjustments.DEFAULT,
        )
        assertArrayEquals(filterOnly, combinedDefault, 1e-5f)

        val adjusted = PageAdjustments(brightness = 0.1f, contrast = 1.2f)
        val combinedAdjusted = PageImageProcessor.combinedColorMatrixValues(
            PageFilter.ORIGINAL,
            adjusted,
        )
        val directAdjusted = PageImageProcessor.adjustmentColorMatrixValues(adjusted)
        assertArrayEquals(directAdjusted, combinedAdjusted, 1e-5f)

        val warmAdjusted = PageImageProcessor.combinedColorMatrixValues(
            PageFilter.WARM_PAPER,
            adjusted,
        )
        assertNotNull(warmAdjusted)
        assertTrue(warmAdjusted!![0] > filterOnly!![0])
    }

    @Test
    fun buildToneAdjustmentLut_matchesColorMatrixFormula() {
        val adj = PageAdjustments(brightness = -0.15f, contrast = 1.35f)
        val matrix = PageImageProcessor.adjustmentColorMatrixValues(adj)!!
        val lut = PageImageProcessor.buildToneAdjustmentLut(adj)!!
        assertEquals(256, lut.size)
        for (v in 0..255) {
            val expected = applyChannel(matrix, v.toFloat()).roundToInt().coerceIn(0, 255)
            assertEquals(expected, lut[v])
        }
    }

    @Test
    fun pageNumberOptionsAndFormatting_behavePredictably() {
        val defaults = ScanPageNumberOptions()
        assertFalse(defaults.enabled)
        assertFalse(defaults.bottomRight)
        assertTrue(defaults.includeTotal)

        assertEquals("1 / 5", PageImageProcessor.formatPageNumberLabel(1, 5, includeTotal = true))
        assertEquals("5 / 5", PageImageProcessor.formatPageNumberLabel(5, 5, includeTotal = true))
        assertEquals("3", PageImageProcessor.formatPageNumberLabel(3, 5, includeTotal = false))
        assertEquals("1 / 1", PageImageProcessor.formatPageNumberLabel(0, 0, includeTotal = true))
        assertEquals("4 / 4", PageImageProcessor.formatPageNumberLabel(4, 2, includeTotal = true))
    }

    private fun applyChannel(matrix: FloatArray, value: Float): Float =
        matrix[0] * value + matrix[4]
}
