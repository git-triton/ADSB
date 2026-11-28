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

/** Color band of a target, based on its altitude difference from the phone and its distance. */
enum class AltitudeBand { RED, YELLOW, GREEN, UNKNOWN }

object AltitudeBands {
    const val RED_LIMIT_FT = 2000
    const val YELLOW_LIMIT_FT = 5000
    /** Red needs the target to be both within ±2000 ft and closer than this. */
    const val RED_DISTANCE_NM = 3.0

    /**
     * [relativeFt] is target altitude minus own altitude, or null if unknown.
     * Red only when within ±2000 ft and closer than 3 NM; within ±2000 ft but
     * farther away shows yellow.
     */
    fun of(relativeFt: Int?, distanceNm: Double): AltitudeBand {
        if (relativeFt == null) return AltitudeBand.UNKNOWN
        val d = kotlin.math.abs(relativeFt)
        return when {
            d <= RED_LIMIT_FT && distanceNm < RED_DISTANCE_NM -> AltitudeBand.RED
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

/** Placement on the heading-up radar. */
object RadarMath {
    /**
     * Where a target at true [bearingDeg] and [distanceNm] goes on a radar of [rangeNm]
     * whose top points at true [headingDeg]. Returns (x, y) as fractions of the radius,
     * x to the right and y downward, so (0, -1) is the top of the outer ring.
     */
    fun toScreen(bearingDeg: Double, distanceNm: Double, rangeNm: Double, headingDeg: Double): Pair<Double, Double> {
        val a = Math.toRadians(bearingDeg - headingDeg)
        val r = distanceNm / rangeNm
        return Pair(r * sin(a), -r * cos(a))
    }

    /** Screen angle, clockwise from up, for something pointing at true [directionDeg]. */
    fun screenAngle(directionDeg: Double, headingDeg: Double): Double =
        ((directionDeg - headingDeg) % 360.0 + 360.0) % 360.0

    /** Ring label, for example 2.5 or 10. */
    fun ringLabel(rangeNm: Int, ring: Int, rings: Int = 4): String {
        val v = rangeNm.toDouble() * ring / rings
        return if (v == Math.floor(v)) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
    }
}
