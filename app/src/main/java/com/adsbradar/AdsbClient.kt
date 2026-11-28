package com.adsbradar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Reads nearby traffic from the adsb.fi open data API (https://adsb.fi).
 * The service allows one request per second, so callers must not poll faster.
 *
 * Uses the v3 lat/lon/dist endpoint, which adsb.fi recommends. If v3 ever answers
 * with something the app cannot read, it switches to the older v2 endpoint for the
 * rest of the session.
 */
class AdsbClient(private val baseUrl: String = "https://opendata.adsb.fi/api") {
    @Volatile private var useV2 = false

    suspend fun fetchNearby(lat: Double, lon: Double, distNm: Int): List<Aircraft> =
        withContext(Dispatchers.IO) {
            val version = if (useV2) "v2" else "v3"
            val body = try {
                get(url(version, lat, lon, distNm))
            } catch (e: HttpStatusException) {
                if (useV2 || e.code == 429) throw e
                useV2 = true
                throw e // the next poll, a second later, uses v2
            }
            val root = JSONObject(body)
            if (!root.has("ac") && !root.has("aircraft") && !useV2) {
                useV2 = true
                throw java.io.IOException("Unexpected v3 response, switching to v2")
            }
            Aircraft.parseResponse(body)
        }

    private fun url(version: String, lat: Double, lon: Double, distNm: Int) = URL(
        String.format(Locale.US, "%s/%s/lat/%.5f/lon/%.5f/dist/%d", baseUrl, version, lat, lon, distNm.coerceIn(1, 250))
    )

    private fun get(url: URL): String {
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 4000
            conn.readTimeout = 4000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "ADSB-Radar-Android/0.4")
            val code = conn.responseCode
            if (code != 200) throw HttpStatusException(code)
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

class HttpStatusException(val code: Int) : java.io.IOException("adsb.fi answered HTTP $code")
