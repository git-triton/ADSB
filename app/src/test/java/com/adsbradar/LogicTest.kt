package com.adsbradar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun bandsFollowTheSpec() {
        assertEquals(AltitudeBand.RED, AltitudeBands.of(0, 1.0))
        assertEquals(AltitudeBand.RED, AltitudeBands.of(-2000, 2.9))
        assertEquals(AltitudeBand.YELLOW, AltitudeBands.of(2001, 1.0))
        assertEquals(AltitudeBand.YELLOW, AltitudeBands.of(-5000, 1.0))
        assertEquals(AltitudeBand.GREEN, AltitudeBands.of(5001, 1.0))
        assertEquals(AltitudeBand.UNKNOWN, AltitudeBands.of(null, 1.0))
    }

    @Test fun sameAltitudeButFarIsYellow() {
        assertEquals(AltitudeBand.YELLOW, AltitudeBands.of(0, 3.0))
        assertEquals(AltitudeBand.YELLOW, AltitudeBands.of(1500, 8.0))
        assertEquals(AltitudeBand.GREEN, AltitudeBands.of(6000, 0.5))
    }

    @Test fun rangeSteps() {
        assertEquals(20, RangeSteps.larger(10))
        assertEquals(5, RangeSteps.smaller(10))
        assertEquals(80, RangeSteps.larger(80))
        assertEquals(2, RangeSteps.smaller(2))
    }

    @Test fun oneDegreeOfLatitudeIsSixtyNm() {
        val d = Geo.distanceNm(32.0, 34.8, 33.0, 34.8)
        assertTrue("was $d", kotlin.math.abs(d - 60.0) < 0.2)
        assertEquals(0.0, Geo.bearingDeg(32.0, 34.8, 33.0, 34.8), 0.01)
        assertEquals(90.0, Geo.bearingDeg(0.0, 0.0, 0.0, 1.0), 0.01)
    }

    @Test fun parsesFeedAndComparesAltitude() {
        val body = """{"ac":[
            {"hex":"4x1234","flight":"ELY001  ","r":"4X-EKA","t":"B738","lat":32.1,"lon":34.8,
             "alt_baro":9000,"alt_geom":9500,"track":270.5,"gs":250.0},
            {"hex":"abc","lat":32.0,"lon":34.9,"alt_baro":"ground"},
            {"hex":"nopos","alt_baro":3000}
        ]}"""
        val list = Aircraft.parseResponse(body)
        assertEquals(2, list.size)
        val a = list[0]
        assertEquals("ELY001", a.label)
        assertEquals("4X-EKA", a.registration)
        assertEquals(9500, a.altGeomFt)
        val own = Ownship(32.0, 34.8, 8000, 90.0, 100.0, 5f)
        val t = toTarget(own, a)
        assertEquals(1500, t.relativeAltFt)
        // Within ±2000 ft but 6 NM away: yellow, not red.
        assertEquals(AltitudeBand.YELLOW, t.band)
        val close = toTarget(own, a.copy(lat = 32.02))
        assertEquals(AltitudeBand.RED, close.band)
        val g = toTarget(own, list[1])
        assertTrue(list[1].onGround)
        assertNull(g.relativeAltFt)
    }
}

class RadarMathTest {
    private fun near(e: Double, a: Double) = assertEquals(e, a, 1e-9)

    @Test fun targetAheadIsAtTopWhateverTheHeading() {
        // Heading 090, target due east at full range: straight up on the screen.
        val (x, y) = RadarMath.toScreen(90.0, 10.0, 10.0, 90.0)
        near(0.0, x); near(-1.0, y)
    }

    @Test fun northUpPlacement() {
        val (x, y) = RadarMath.toScreen(90.0, 5.0, 10.0, 0.0)
        near(0.5, x); near(0.0, y)
        val (x2, y2) = RadarMath.toScreen(180.0, 10.0, 10.0, 0.0)
        near(0.0, x2); near(1.0, y2)
    }

    @Test fun screenAngleWraps() {
        near(350.0, RadarMath.screenAngle(10.0, 20.0))
        near(0.0, RadarMath.screenAngle(270.0, 270.0))
    }

    @Test fun ringLabels() {
        assertEquals("2.5", RadarMath.ringLabel(10, 1))
        assertEquals("10", RadarMath.ringLabel(10, 4))
        assertEquals("0.5", RadarMath.ringLabel(2, 1))
    }

    @Test fun headingBlendTakesShortWay() {
        near(0.0, Headings.blend(350.0, 10.0, 0.5))
    }
}

class DemoTrafficTest {
    @Test fun showsAllThreeColorsNearby() {
        val own = DemoTraffic.STAND_IN
        for (t in listOf(0.0, 37.5, 1234.0)) {
            val targets = DemoTraffic.generate(own, t).map { toTarget(own, it) }
            assertEquals(8, targets.size)
            assertTrue(targets.all { it.distanceNm <= 10.0 })
            assertTrue(targets.all { it.aircraft.trackDeg!! in 0.0..360.0 })
            val bands = targets.map { it.band }.toSet()
            assertEquals(setOf(AltitudeBand.RED, AltitudeBand.YELLOW, AltitudeBand.GREEN), bands)
        }
    }

    @Test fun circlingTrackIsAtRightAngleToBearing() {
        val own = DemoTraffic.STAND_IN
        val first = toTarget(own, DemoTraffic.generate(own, 0.0)[0])
        val diff = RadarMath.screenAngle(first.aircraft.trackDeg!!, first.bearingDeg)
        assertEquals(90.0, diff, 1.0)
    }
}
