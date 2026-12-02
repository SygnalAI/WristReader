package com.sygnalai.wristreader.shared.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GeometryTest {
    @Test fun columnWidth_xiaomiWatch5() = assertEquals(380, Geometry.columnWidthPx(480))

    @Test fun fadeBand_xiaomiWatch5() = assertEquals(146.63f, Geometry.fadeBandHalfHeightPx(480, 380), 0.01f)

    @Test fun fadeBand_columnWiderThanScreen_isZero() = assertEquals(0f, Geometry.fadeBandHalfHeightPx(480, 500), 0f)

    @Test fun defaultStep_isM16dp() = assertEquals(16f, Geometry.TEXT_SIZE_STEPS_DP[Geometry.DEFAULT_STEP], 0f)

    @Test fun metrics_forScreen() {
        val m = DeviceMetrics.forScreen(480, 480, 2f, true)
        assertEquals(listOf(26f, 29f, 32f, 36f, 40f), m.emPx)
        assertEquals(380, m.columnWidthPx)
        assertEquals(true, m.isRound)
    }

    @Test fun metricsVersion_stableAndSensitive() {
        val a = DeviceMetrics.forScreen(480, 480, 2f, true)
        val b = DeviceMetrics.forScreen(480, 480, 2f, true)
        val c = DeviceMetrics.forScreen(480, 480, 2.25f, true)
        assertEquals(a.metricsVersion, b.metricsVersion)
        assertNotEquals(a.metricsVersion, c.metricsVersion)
    }
}
