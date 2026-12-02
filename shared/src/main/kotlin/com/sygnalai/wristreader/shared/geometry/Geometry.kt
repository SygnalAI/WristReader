package com.sygnalai.wristreader.shared.geometry

import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Screen geometry rules from spec §7.2 and §10.3. All values derive from the real screen. */
object Geometry {
    /** Text size steps XS, S, M, L, XL in dp (not sp: the app's own steps replace system font scaling). */
    val TEXT_SIZE_STEPS_DP: List<Float> = listOf(13f, 14.5f, 16f, 18f, 20f)
    const val DEFAULT_STEP = 2

    /** Column width = 380/480 of the screen width. */
    fun columnWidthPx(screenWidthPx: Int): Int = (screenWidthPx * 380f / 480f).roundToInt()

    /** Half-height of the central band where a full column line fits inside the circle: sqrt(R² − (W/2)²). */
    fun fadeBandHalfHeightPx(screenDiameterPx: Int, columnWidthPx: Int): Float {
        if (columnWidthPx >= screenDiameterPx) return 0f
        val r = screenDiameterPx / 2f
        val halfW = columnWidthPx / 2f
        return sqrt(r * r - halfW * halfW)
    }
}

/** Watch screen metrics published at /device so the phone can compile and preview for the real screen. */
data class DeviceMetrics(
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val density: Float,
    val isRound: Boolean,
    val emPx: List<Float>,
    val columnWidthPx: Int,
) {
    /** Stable fingerprint of all fields: identical metrics give the same number on every device and run. */
    val metricsVersion: Int
        get() = listOf(screenWidthPx, screenHeightPx, density, isRound, emPx, columnWidthPx).hashCode()

    companion object {
        fun forScreen(widthPx: Int, heightPx: Int, density: Float, isRound: Boolean): DeviceMetrics = DeviceMetrics(
            screenWidthPx = widthPx,
            screenHeightPx = heightPx,
            density = density,
            isRound = isRound,
            emPx = Geometry.TEXT_SIZE_STEPS_DP.map { it * density },
            columnWidthPx = Geometry.columnWidthPx(widthPx),
        )
    }
}
