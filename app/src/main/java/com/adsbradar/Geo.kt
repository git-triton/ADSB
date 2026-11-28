package com.adsbradar

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Small geographic helpers. Distances are in nautical miles, angles in degrees. */
object Geo {
    private const val EARTH_RADIUS_NM = 3440.065
    const val METERS_TO_FEET = 3.28084

    /** Great-circle distance between two points, in nautical miles. */
    fun distanceNm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = Math.toRadians(lat2 - lat1)
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * EARTH_RADIUS_NM * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Initial true bearing from point 1 to point 2, 0..360 degrees. */
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dl = Math.toRadians(lon2 - lon1)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}

/** Color band of a target, based on its altitude difference from the phone. */
enum class AltitudeBand { RED, YELLOW, GREEN, UNKNOWN }

object AltitudeBands {
    const val RED_LIMIT_FT = 2000
    const val YELLOW_LIMIT_FT = 5000

    /** [relativeFt] is target altitude minus own altitude, or null if unknown. */
    fun of(relativeFt: Int?): AltitudeBand {
        if (relativeFt == null) return AltitudeBand.UNKNOWN
        val d = kotlin.math.abs(relativeFt)
        return when {
            d <= RED_LIMIT_FT -> AltitudeBand.RED
            d <= YELLOW_LIMIT_FT -> AltitudeBand.YELLOW
            else -> AltitudeBand.GREEN
        }
    }
}

/** The range steps the +/- buttons move between, in nautical miles. */
object RangeSteps {
    val STEPS_NM = listOf(2, 5, 10, 20, 40, 80)
    const val DEFAULT_NM = 10

    fun larger(current: Int): Int = STEPS_NM.firstOrNull { it > current } ?: STEPS_NM.last()
    fun smaller(current: Int): Int = STEPS_NM.lastOrNull { it < current } ?: STEPS_NM.first()
}
