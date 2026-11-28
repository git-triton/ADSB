package com.adsbradar

import kotlin.math.cos
import kotlin.math.sin

/**
 * Fake traffic for trying the app at home. Aircraft circle or fly straight lines around
 * the given position, all within 10 NM, at altitudes chosen so all three color bands show up.
 */
object DemoTraffic {
    /** Stand-in position (near Herzliya airfield) when there is no GPS fix indoors. */
    val STAND_IN = Ownship(
        lat = 32.180, lon = 34.834, altFt = 3000, trackDeg = null, speedKt = null,
        accuracyM = null, moving = false, standIn = true,
    )

    private data class Circler(
        val callsign: String, val reg: String, val radiusNm: Double,
        val startDeg: Double, val degPerSec: Double, val relAltFt: Int,
    )

    private data class Straight(
        val callsign: String, val reg: String, val trackDeg: Double,
        val offsetNm: Double, val speedKt: Double, val relAltFt: Int,
    )

    private val circlers = listOf(
        Circler("DEMO01", "4X-DMA", 1.5, 0.0, 3.0, 300),       // red
        Circler("DEMO02", "4X-DMB", 3.0, 120.0, -1.5, -1500),  // yellow: near your altitude but 3 NM away
        Circler("DEMO03", "4X-DMC", 5.0, 240.0, 1.0, 3500),    // yellow
        Circler("DEMO04", "4X-DMD", 7.0, 60.0, -0.8, -4200),   // yellow
        Circler("DEMO05", "4X-DME", 9.0, 300.0, 0.5, 9000),   // green
    )

    private val straights = listOf(
        Straight("DEMO06", "4X-DMF", 90.0, 2.0, 120.0, 1000),    // red while closer than 3 NM
        Straight("DEMO07", "4X-DMG", 225.0, -4.0, 250.0, 6000),  // green
        Straight("DEMO08", "4X-DMH", 0.0, 5.0, 180.0, -3000),    // yellow
    )

    /** Traffic around [own] at [timeSec] seconds since some start time. */
    fun generate(own: Ownship, timeSec: Double): List<Aircraft> {
        val baseAlt = own.altFt ?: 3000
        val out = ArrayList<Aircraft>()
        for (c in circlers) {
            val ang = c.startDeg + c.degPerSec * timeSec
            val (lat, lon) = offset(own, c.radiusNm * sin(Math.toRadians(ang)), c.radiusNm * cos(Math.toRadians(ang)))
            val track = ((ang + if (c.degPerSec >= 0) 90.0 else -90.0) % 360.0 + 360.0) % 360.0
            val gs = Math.toRadians(kotlin.math.abs(c.degPerSec)) * c.radiusNm * 3600.0
            out += aircraft(c.callsign, c.reg, lat, lon, baseAlt + c.relAltFt, track, gs)
        }
        for (s in straights) {
            // Fly a 16 NM line through a point [offsetNm] to the side of own position, then repeat.
            val legNm = 16.0
            val along = ((s.speedKt / 3600.0 * timeSec) % legNm) - legNm / 2
            val t = Math.toRadians(s.trackDeg)
            val east = along * sin(t) + s.offsetNm * cos(t)
            val north = along * cos(t) - s.offsetNm * sin(t)
            val (lat, lon) = offset(own, east, north)
            out += aircraft(s.callsign, s.reg, lat, lon, baseAlt + s.relAltFt, s.trackDeg, s.speedKt)
        }
        return out
    }

    private fun offset(own: Ownship, eastNm: Double, northNm: Double): Pair<Double, Double> {
        val lat = own.lat + northNm / 60.0
        val lon = own.lon + eastNm / (60.0 * cos(Math.toRadians(own.lat)))
        return lat to lon
    }

    private fun aircraft(cs: String, reg: String, lat: Double, lon: Double, alt: Int, track: Double, gs: Double) =
        Aircraft(
            hex = cs.lowercase(), callsign = cs, registration = reg, type = "C172",
            lat = lat, lon = lon, altBaroFt = alt, altGeomFt = alt, onGround = false,
            trackDeg = track, groundSpeedKt = gs, seenPosSec = 0.0,
        )
}
