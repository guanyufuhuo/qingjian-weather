package com.qingjian.weather.location

import android.content.Context
import android.location.Geocoder
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LocatedCity(
    val cityId: String,
    val name: String,
    val distanceKm: Float,
    val address: String? = null,
    val accuracyMeters: Float = 0f,
    val matchedAt: Long = System.currentTimeMillis(),
)

/**
 * 经纬度 → 中国天气网城市编码。
 * 数据源：中国天气网官方城市坐标表（i.tq121.com.cn/j/webgis_v2/city.json，3240 个城市/区县，
 * 已打包为 assets/city_coords.json），完全离线匹配，无需第三方 API Key。
 */
class CityLocator(context: Context) {
    private val appContext = context.applicationContext
    private val cities: List<CityEntry> by lazy { loadCities() }

    /** 匹配最近的天气站；输入为 Android GPS 返回的 WGS-84 坐标 */
    fun nearest(fix: GpsFix, address: String? = null): LocatedCity {
        val (gcjLon, gcjLat) = wgs84ToGcj02(fix.longitude, fix.latitude)
        var best = cities[0]
        var bestKm = Float.MAX_VALUE
        for (city in cities) {
            val km = haversineKm(gcjLat, gcjLon, city.lat, city.lon)
            if (km < bestKm) {
                bestKm = km
                best = city
            }
        }
        return LocatedCity(
            cityId = best.id,
            name = best.name,
            distanceKm = bestKm,
            address = address,
            accuracyMeters = fix.accuracyMeters,
            matchedAt = System.currentTimeMillis(),
        )
    }

    /** 可选的系统级逆地理编码，仅用于展示更完整的「省市区」地址；失败不影响天气匹配 */
    suspend fun reverseAddress(fix: GpsFix): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        withTimeoutOrNull(1800L) {
            runCatching {
                @Suppress("DEPRECATION")
                val geocoder = Geocoder(appContext, Locale.CHINA)
                val list = geocoder.getFromLocation(fix.latitude, fix.longitude, 1)
                val addr = list?.firstOrNull() ?: return@runCatching null
                val parts = listOfNotNull(
                    addr.adminArea,
                    addr.subAdminArea,
                    addr.locality,
                    addr.subLocality,
                ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                val text = parts.joinToString("")
                if (text.any { it.code >= 0x4E00 && it.code <= 0x9FFF }) text.take(28) else null
            }.getOrNull()
        }
    }

    private fun loadCities(): List<CityEntry> {
        val json = appContext.assets.open("city_coords.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JsonParser.parseString(json).asJsonArray
        return array.mapNotNull { el ->
            val row = el.asJsonArray
            if (row.size() < 4) return@mapNotNull null
            val lon = row[2].asDouble
            val lat = row[3].asDouble
            if (lon !in 73.0..136.0 || lat !in 3.0..54.0) return@mapNotNull null
            CityEntry(row[0].asString, row[1].asString, lon, lat)
        }
    }

    private data class CityEntry(val id: String, val name: String, val lon: Double, val lat: Double)

    companion object {
        private const val PI_VALUE = PI
        private const val A = 6378245.0
        private const val EE = 0.00669342162296594323

        fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
            val dLat = (lat2 - lat1) * PI_VALUE / 180.0
            val dLon = (lon2 - lon1) * PI_VALUE / 180.0
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(lat1 * PI_VALUE / 180.0) * cos(lat2 * PI_VALUE / 180.0) *
                sin(dLon / 2) * sin(dLon / 2)
            return (2 * 6371.0 * atan2(sqrt(a), sqrt(1 - a))).toFloat()
        }

        /** WGS-84 → GCJ-02（中国天气网城市坐标采用 GCJ-02），境外坐标原样返回 */
        fun wgs84ToGcj02(lon: Double, lat: Double): Pair<Double, Double> {
            if (lon < 72.004 || lon > 137.8347 || lat < 0.8293 || lat > 55.8271) return lon to lat
            var dLat = transformLat(lon - 105.0, lat - 35.0)
            var dLon = transformLon(lon - 105.0, lat - 35.0)
            val radLat = lat / 180.0 * PI_VALUE
            var magic = sin(radLat)
            magic = 1 - EE * magic * magic
            val sqrtMagic = sqrt(magic)
            dLat = (dLat * 180.0) / ((A * (1 - EE)) / (magic * sqrtMagic) * PI_VALUE)
            dLon = (dLon * 180.0) / (A / sqrtMagic * cos(radLat) * PI_VALUE)
            return (lon + dLon) to (lat + dLat)
        }

        private fun transformLat(x: Double, y: Double): Double {
            var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
            ret += (20.0 * sin(6.0 * x * PI_VALUE) + 20.0 * sin(2.0 * x * PI_VALUE)) * 2.0 / 3.0
            ret += (20.0 * sin(y * PI_VALUE) + 40.0 * sin(y / 3.0 * PI_VALUE)) * 2.0 / 3.0
            ret += (160.0 * sin(y / 12.0 * PI_VALUE) + 320 * sin(y * PI_VALUE / 30.0)) * 2.0 / 3.0
            return ret
        }

        private fun transformLon(x: Double, y: Double): Double {
            var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
            ret += (20.0 * sin(6.0 * x * PI_VALUE) + 20.0 * sin(2.0 * x * PI_VALUE)) * 2.0 / 3.0
            ret += (20.0 * sin(x * PI_VALUE) + 40.0 * sin(x / 3.0 * PI_VALUE)) * 2.0 / 3.0
            ret += (150.0 * sin(x / 12.0 * PI_VALUE) + 300.0 * sin(x / 30.0 * PI_VALUE)) * 2.0 / 3.0
            return ret
        }

    }
}
