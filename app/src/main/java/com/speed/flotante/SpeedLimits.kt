package com.speed.flotante

import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val MAX_ROAD_DISTANCE = 30.0 // m
private const val MAX_ANGLE = 45.0 // grados entre el rumbo y la vía
private const val RETRY_MS = 15_000L

private class Road(
    val id: Long,
    val oneway: Boolean,
    val forward: Int?,
    val backward: Int?,
    val lats: DoubleArray,
    val lons: DoubleArray,
)

/** Descarga las vías cercanas de OpenStreetMap (Overpass) y busca en local en cuál estamos. */
class SpeedLimits {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var roads = emptyList<Road>()
    private var center: Location? = null
    private var radius = 0
    private var loading = false
    private var retryAt = 0L
    private var lastRoadId = 0L

    /** Límite en km/h de la vía actual, o null si no se conoce. Llamar desde el hilo principal. */
    fun update(loc: Location): Int? {
        val moved = center?.distanceTo(loc)
        if ((moved == null || moved > radius / 2) && !loading && SystemClock.elapsedRealtime() >= retryAt) {
            download(loc)
        }
        return match(loc)
    }

    fun close() {
        executor.shutdownNow()
    }

    private fun download(loc: Location) {
        loading = true
        val newRadius = if (loc.speed > 20) 3000 else 1000
        executor.execute {
            val result = runCatching { fetch(loc.latitude, loc.longitude, newRadius) }
            main.post {
                loading = false
                result.onSuccess {
                    roads = it
                    center = loc
                    radius = newRadius
                }.onFailure {
                    Log.w("SpeedLimits", "Fallo al consultar Overpass", it)
                    retryAt = SystemClock.elapsedRealtime() + RETRY_MS
                }
            }
        }
    }

    private fun fetch(lat: Double, lon: Double, radius: Int): List<Road> {
        val query = "[out:json][timeout:20];way(around:$radius,$lat,$lon)" +
            "[highway~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street)(_link)?$\"];" +
            "out tags geom;"
        val conn = URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 25_000
            conn.doOutput = true
            conn.setRequestProperty("User-Agent", "FloatingSpeedometer/1.0")
            conn.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
            return parse(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(json: String): List<Road> {
        val root = JSONObject(json)
        // Overpass devuelve 200 con "remark" si la consulta se corta a medias.
        if (root.has("remark")) error(root.getString("remark"))
        val elements = root.getJSONArray("elements")
        return List(elements.length()) { i ->
            val way = elements.getJSONObject(i)
            val tags = way.getJSONObject("tags")
            val geometry = way.getJSONArray("geometry")
            val both = parseLimit(tags.optString("maxspeed"))
            Road(
                id = way.getLong("id"),
                oneway = tags.optString("oneway") == "yes" || tags.optString("junction") == "roundabout" ||
                    (tags.optString("highway") == "motorway" && tags.optString("oneway") != "no"),
                forward = parseLimit(tags.optString("maxspeed:forward")) ?: both,
                backward = parseLimit(tags.optString("maxspeed:backward")) ?: both,
                lats = DoubleArray(geometry.length()) { geometry.getJSONObject(it).getDouble("lat") },
                lons = DoubleArray(geometry.length()) { geometry.getJSONObject(it).getDouble("lon") },
            )
        }
    }

    private fun parseLimit(value: String): Int? {
        val number = value.removeSuffix("mph").trim().toIntOrNull() ?: return null
        return if (value.endsWith("mph")) (number * 1.609344).roundToInt() else number
    }

    private fun match(loc: Location): Int? {
        val useBearing = loc.hasBearing() && loc.speed > 2
        val mLat = 111_320.0
        val mLon = mLat * cos(Math.toRadians(loc.latitude))
        var best = Double.MAX_VALUE
        var limit: Int? = null
        var bestId = 0L
        for (road in roads) {
            for (i in 0 until road.lats.size - 1) {
                // Coordenadas en metros con nosotros en el origen.
                val ax = (road.lons[i] - loc.longitude) * mLon
                val ay = (road.lats[i] - loc.latitude) * mLat
                val dx = (road.lons[i + 1] - loc.longitude) * mLon - ax
                val dy = (road.lats[i + 1] - loc.latitude) * mLat - ay
                val len2 = dx * dx + dy * dy
                if (len2 == 0.0) continue
                val t = (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
                val distance = hypot(ax + t * dx, ay + t * dy)
                if (distance > MAX_ROAD_DISTANCE) continue

                var score = distance
                var forward = true
                if (useBearing) {
                    val angle = angleDiff(loc.bearing.toDouble(), Math.toDegrees(atan2(dx, dy)))
                    forward = angle <= 90
                    val diff = if (forward || road.oneway) angle else 180 - angle
                    if (diff > MAX_ANGLE) continue
                    score += diff * 0.3
                }
                // Evita saltar entre vías paralelas por el ruido del GPS.
                if (road.id == lastRoadId) score -= 5
                if (score < best) {
                    best = score
                    limit = if (forward) road.forward else road.backward
                    bestId = road.id
                }
            }
        }
        lastRoadId = bestId
        return limit
    }

    private fun angleDiff(a: Double, b: Double): Double {
        val d = abs(a - b) % 360
        return if (d > 180) 360 - d else d
    }
}
