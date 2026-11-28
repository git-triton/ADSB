package com.adsbradar

import org.json.JSONObject

/** One aircraft as reported by the adsb.fi open data feed (readsb JSON format). */
data class Aircraft(
    val hex: String,
    /** Call sign (field "flight"), trimmed. */
    val callsign: String?,
    /** Registration / tail number (field "r"). */
    val registration: String?,
    val type: String?,
    val lat: Double,
    val lon: Double,
    /** Barometric altitude in feet, null when unknown or on the ground. */
    val altBaroFt: Int?,
    /** Geometric (GNSS) altitude in feet, null when not reported. */
    val altGeomFt: Int?,
    val onGround: Boolean,
    /** Track over ground in degrees, null when unknown. */
    val trackDeg: Double?,
    val groundSpeedKt: Double?,
    /** Seconds since the position was last updated. */
    val seenPosSec: Double?,
) {
    /** Best label for the target: call sign, then registration, then the hex code. */
    val label: String get() = callsign?.takeIf { it.isNotBlank() } ?: registration ?: hex.uppercase()

    companion object {
        /** Parses the feed response. Accepts both "ac" (v2) and "aircraft" (v1) arrays. */
        fun parseResponse(body: String): List<Aircraft> {
            val root = JSONObject(body)
            val arr = root.optJSONArray("ac") ?: root.optJSONArray("aircraft") ?: return emptyList()
            val out = ArrayList<Aircraft>(arr.length())
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { parse(it) }?.let { out.add(it) }
            }
            return out
        }

        fun parse(o: JSONObject): Aircraft? {
            if (!o.has("lat") || !o.has("lon")) return null
            val baro = o.opt("alt_baro")
            val onGround = baro is String && baro.equals("ground", ignoreCase = true)
            return Aircraft(
                hex = o.optString("hex", "?"),
                callsign = o.optStringOrNull("flight")?.trim(),
                registration = o.optStringOrNull("r")?.trim(),
                type = o.optStringOrNull("t")?.trim(),
                lat = o.getDouble("lat"),
                lon = o.getDouble("lon"),
                altBaroFt = (baro as? Number)?.toInt(),
                altGeomFt = o.optNumberOrNull("alt_geom")?.toInt(),
                onGround = onGround,
                trackDeg = o.optNumberOrNull("track")?.toDouble()
                    ?: o.optNumberOrNull("true_heading")?.toDouble(),
                groundSpeedKt = o.optNumberOrNull("gs")?.toDouble(),
                seenPosSec = o.optNumberOrNull("seen_pos")?.toDouble(),
            )
        }

        private fun JSONObject.optStringOrNull(key: String): String? =
            if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotEmpty() } else null

        private fun JSONObject.optNumberOrNull(key: String): Number? = opt(key) as? Number
    }
}
