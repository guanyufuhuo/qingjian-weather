package com.qingjian.weather

import com.google.gson.JsonParser
import com.qingjian.weather.data.AlarmData
import com.qingjian.weather.data.HourlyData
import com.qingjian.weather.data.SkData
import com.qingjian.weather.data.WeatherSnapshot
import com.qingjian.weather.data.buildWeatherAdvice
import com.qingjian.weather.location.CityLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocationAndAdviceTest {
    @Test
    fun wgs84ToGcj02BeijingLandmark() {
        val (lon, lat) = CityLocator.wgs84ToGcj02(116.397428, 39.908723)
        assertEquals(116.4037, lon, 0.002)
        assertEquals(39.9101, lat, 0.002)
    }

    @Test
    fun haversineBeijingToShanghai() {
        val km = CityLocator.haversineKm(39.90403, 116.407526, 31.230416, 121.473701)
        assertEquals(1067f, km, 8f)
    }

    @Test
    fun cityAssetCoversAllWeatherCnStations() {
        val file = File("src/main/assets/city_coords.json")
        assertTrue(file.exists())
        val rows = JsonParser.parseString(file.readText(Charsets.UTF_8)).asJsonArray
        assertEquals(3240, rows.size())
        val ids = rows.map { it.asJsonArray[0].asString }.toSet()
        assertTrue("101010100" in ids)
        assertTrue("101020100" in ids)
        assertTrue("101280601" in ids)
    }

    @Test
    fun adviceIncludesClothingRainAndAlarm() {
        val snapshot = WeatherSnapshot(
            sk = SkData(
                temp = "3.5",
                weather = "小雨",
                weathercode = "d02",
                WD = "北风",
                WS = "6级",
                aqi = "168",
            ),
            alarms = listOf(AlarmData(w5 = "大风", w13 = "北京市发布大风蓝色预警")),
            hourly = listOf(HourlyData(jg = "70")),
        )
        val advice = buildWeatherAdvice(snapshot)
        assertTrue(advice.headline.contains("3.5℃"))
        assertTrue(advice.headline.contains("厚外套"))
        val titles = advice.chips.map { it.title }
        assertTrue("穿衣" in titles)
        assertTrue("雨具" in titles)
        assertTrue("预警" in titles)
        assertTrue(advice.summary.contains("预警"))
    }
}
