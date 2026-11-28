package com.adsbradar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Reads nearby traffic from the adsb.fi open data API.
 * The service allows about one request per second, so callers must not poll faster.
 */
class AdsbClient(private val baseUrl: String = "https://opendata.adsb.fi/api/v2") {

    suspend fun fetchNearby(lat: Double, lon: Double, distNm: Int): List<Aircraft> =
        withContext(Dispatchers.IO) {
            val url = URL(
                String.format(Locale.US, "%s/lat/%.5f/lon/%.5f/dist/%d", baseUrl, lat, lon, distNm.coerceIn(1, 250))
            )
            val conn = url.openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("User-Agent", "ADSB-Radar-Android/0.1")
                val code = conn.responseCode
                if (code != 200) throw java.io.IOException("adsb.fi answered HTTP $code")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                Aircraft.parseResponse(body)
            } finally {
                conn.disconnect()
            }
        }
}
