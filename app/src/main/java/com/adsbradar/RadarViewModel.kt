package com.adsbradar

import android.app.Application
import android.hardware.GeomagneticField
import android.location.Location
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The phone's own position and motion. Altitudes are in feet above the WGS84 ellipsoid. */
data class Ownship(
    val lat: Double,
    val lon: Double,
    val altFt: Int?,
    /** Direction of travel in degrees, null when standing still or unknown. */
    val trackDeg: Double?,
    val speedKt: Double?,
    val accuracyM: Float?,
    /** True when moving fast enough for the GPS track to be trusted. */
    val moving: Boolean = false,
    /** Compass declination at this position, added to a magnetic heading to get true. */
    val declinationDeg: Double = 0.0,
    /** True for the demo mode's stand-in position, used before a real GPS fix. */
    val standIn: Boolean = false,
)

/** An aircraft as seen from the phone. */
data class Target(
    val aircraft: Aircraft,
    val distanceNm: Double,
    val bearingDeg: Double,
    /** Target altitude minus own altitude in feet, null when either is unknown. */
    val relativeAltFt: Int?,
    val band: AltitudeBand,
)

enum class HeadingSource { GPS, COMPASS, NONE }

data class RadarState(
    val ownship: Ownship? = null,
    /** Compass heading in degrees true, null if the phone has no compass. */
    val compassDeg: Double? = null,
    val rangeNm: Int = RangeSteps.DEFAULT_NM,
    val targets: List<Target> = emptyList(),
    /** Elapsed-realtime millis of the last good traffic update, 0 if none yet. */
    val lastTrafficMs: Long = 0L,
    val nowMs: Long = 0L,
    val error: String? = null,
    /** Demo mode shows fake traffic instead of the adsb.fi feed. */
    val demo: Boolean = false,
) {
    /** Which way is up on the radar: GPS track when moving, else the compass. */
    val headingSource: HeadingSource get() = when {
        ownship?.moving == true && ownship.trackDeg != null -> HeadingSource.GPS
        compassDeg != null -> HeadingSource.COMPASS
        else -> HeadingSource.NONE
    }

    /** The true direction drawn at the top of the radar, 0 (north up) if unknown. */
    val mapHeadingDeg: Double get() = when (headingSource) {
        HeadingSource.GPS -> ownship!!.trackDeg!!
        HeadingSource.COMPASS -> compassDeg!!
        HeadingSource.NONE -> 0.0
    }

    val dataAgeSec: Long? get() = if (lastTrafficMs == 0L) null else (nowMs - lastTrafficMs) / 1000
}

class RadarViewModel(app: Application) : AndroidViewModel(app) {
    private val tracker = LocationTracker(app)
    private val client = AdsbClient()
    private val compass = HeadingSensor(app)

    private val _state = MutableStateFlow(RadarState())
    val state: StateFlow<RadarState> = _state.asStateFlow()

    private var rawAircraft: List<Aircraft> = emptyList()
    private var locationJob: Job? = null
    private var pollJob: Job? = null
    private var compassJob: Job? = null

    /** Call once location permission is granted. */
    fun start() {
        if (locationJob == null) {
            locationJob = viewModelScope.launch {
                tracker.updates(500L).collect { onLocation(it) }
            }
        }
        if (compassJob == null) {
            compassJob = viewModelScope.launch {
                compass.updates().collect { magnetic ->
                    _state.update {
                        val decl = it.ownship?.declinationDeg ?: 0.0
                        it.copy(compassDeg = (magnetic + decl + 360.0) % 360.0)
                    }
                }
            }
        }
        if (pollJob == null) {
            pollJob = viewModelScope.launch { pollLoop() }
        }
    }

    fun zoomIn() = setRange(RangeSteps.smaller(_state.value.rangeNm))
    fun zoomOut() = setRange(RangeSteps.larger(_state.value.rangeNm))

    fun toggleDemo() {
        val on = !_state.value.demo
        rawAircraft = emptyList()
        _state.update {
            it.copy(
                demo = on,
                lastTrafficMs = 0L,
                error = null,
                targets = emptyList(),
                ownship = when {
                    on && it.ownship == null -> DemoTraffic.STAND_IN
                    !on && it.ownship?.standIn == true -> null
                    else -> it.ownship
                },
            )
        }
        recompute()
    }

    private fun setRange(nm: Int) {
        _state.update { it.copy(rangeNm = nm) }
        recompute()
    }

    private fun onLocation(loc: Location) {
        val moving = loc.hasSpeed() && loc.speed > 2.0f // about 4 knots
        val own = Ownship(
            lat = loc.latitude,
            lon = loc.longitude,
            altFt = if (loc.hasAltitude()) (loc.altitude * Geo.METERS_TO_FEET).toInt() else null,
            trackDeg = if (moving && loc.hasBearing()) loc.bearing.toDouble() else _state.value.ownship?.trackDeg,
            speedKt = if (loc.hasSpeed()) loc.speed * 1.943844 else null,
            accuracyM = if (loc.hasAccuracy()) loc.accuracy else null,
            moving = moving && loc.hasBearing(),
            declinationDeg = GeomagneticField(
                loc.latitude.toFloat(), loc.longitude.toFloat(), loc.altitude.toFloat(), System.currentTimeMillis()
            ).declination.toDouble(),
        )
        _state.update { it.copy(ownship = own, nowMs = SystemClock.elapsedRealtime()) }
        recompute()
    }

    private suspend fun pollLoop() {
        while (viewModelScope.isActive) {
            val started = SystemClock.elapsedRealtime()
            val own = _state.value.ownship
            if (_state.value.demo && own != null) {
                rawAircraft = DemoTraffic.generate(own, started / 1000.0)
                _state.update { it.copy(lastTrafficMs = SystemClock.elapsedRealtime(), error = null) }
                recompute()
            } else if (own != null) {
                try {
                    // Ask a little wider than the view so targets do not pop in at the edge.
                    val fetched = client.fetchNearby(own.lat, own.lon, _state.value.rangeNm + 2)
                    if (_state.value.demo) continue // demo switched on while fetching
                    rawAircraft = fetched
                    _state.update { it.copy(lastTrafficMs = SystemClock.elapsedRealtime(), error = null) }
                    recompute()
                } catch (e: Exception) {
                    _state.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
                }
            }
            _state.update { it.copy(nowMs = SystemClock.elapsedRealtime()) }
            // adsb.fi allows about one request per second.
            val wait = 1000L - (SystemClock.elapsedRealtime() - started)
            delay(wait.coerceAtLeast(250L))
        }
    }

    private fun recompute() {
        val s = _state.value
        val own = s.ownship ?: return
        val targets = rawAircraft.asSequence()
            .distinctBy { it.hex }
            .filter { !it.onGround } // airplanes on the ground are not shown
            .map { ac -> toTarget(own, ac) }
            .filter { it.distanceNm <= s.rangeNm }
            .sortedBy { it.distanceNm }
            .toList()
        _state.update { it.copy(targets = targets) }
    }
}

/** Works out where an aircraft is relative to the phone, and its color band. */
fun toTarget(own: Ownship, ac: Aircraft): Target {
    // Phone GPS altitude is geometric, so compare against the target's geometric
    // altitude when it reports one, else its barometric altitude.
    val targetAlt = if (ac.onGround) null else (ac.altGeomFt ?: ac.altBaroFt)
    val rel = if (own.altFt != null && targetAlt != null) targetAlt - own.altFt else null
    val distance = Geo.distanceNm(own.lat, own.lon, ac.lat, ac.lon)
    return Target(
        aircraft = ac,
        distanceNm = distance,
        bearingDeg = Geo.bearingDeg(own.lat, own.lon, ac.lat, ac.lon),
        relativeAltFt = rel,
        band = AltitudeBands.of(rel, distance),
    )
}
