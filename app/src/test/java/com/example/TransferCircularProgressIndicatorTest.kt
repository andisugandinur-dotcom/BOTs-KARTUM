package com.example

import com.example.core.transfer.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TransferCircularProgressIndicatorTest {

    @Test
    fun testProgressFractionCalculations() {
        assertEquals(0.0f, FormatUtils.progressFraction(0L, 1000L), 0.001f)
        assertEquals(0.5f, FormatUtils.progressFraction(500L, 1000L), 0.001f)
        assertEquals(1.0f, FormatUtils.progressFraction(1000L, 1000L), 0.001f)
        assertEquals(1.0f, FormatUtils.progressFraction(1200L, 1000L), 0.001f)
        assertEquals(0.0f, FormatUtils.progressFraction(0L, 0L), 0.001f)
    }

    @Test
    fun testProgressPercentCalculations() {
        assertEquals(0, FormatUtils.progressPercent(0L, 500L))
        assertEquals(25, FormatUtils.progressPercent(250L, 1000L))
        assertEquals(50, FormatUtils.progressPercent(500L, 1000L))
        assertEquals(99, FormatUtils.progressPercent(999L, 1000L))
        assertEquals(100, FormatUtils.progressPercent(1000L, 1000L))
        assertEquals(100, FormatUtils.progressPercent(1500L, 1000L))
    }

    @Test
    fun testFractionCoercion() {
        val negativeProgress = -1
        val fractionNegative = if (negativeProgress < 0) -1f else (negativeProgress / 100f).coerceIn(0f, 1f)
        assertEquals(-1f, fractionNegative, 0.001f)

        val normalProgress = 75
        val fractionNormal = (normalProgress / 100f).coerceIn(0f, 1f)
        assertEquals(0.75f, fractionNormal, 0.001f)

        val overflowProgress = 150
        val fractionOverflow = (overflowProgress / 100f).coerceIn(0f, 1f)
        assertEquals(1.0f, fractionOverflow, 0.001f)
    }
}
