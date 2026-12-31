package com.qingjian.weather

import com.google.gson.Gson
import com.qingjian.weather.data.AlarmData
import com.qingjian.weather.data.SkData
import com.qingjian.weather.data.WeatherRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherRepositoryTest {
    @Test
    fun parseRealSkResponse() {
        val raw = """var dataSK={"nameen":"beijing","cityname":"北京","city":"101010100","temp":"-3.5","WD":"西北风","WS":"3级","SD":"22%","qy":"1028","njd":"30km","time":"08:55","aqi":"20","weather":"多云","weathercode":"d01","date":"12月31日(星期四)"}"""
        val json = WeatherRepository.extractJsonObject(raw, "dataSK")
        val sk = Gson().fromJson(json, SkData::class.java)
        assertEquals("北京", sk.cityname)
        assertEquals("-3.5", sk.temp)
        assertEquals("多云", sk.weather)
    }

    @Test
    fun parseDingzhiWeatherInfo() {
        val raw = """var cityDZ101010100 ={"weatherinfo":{"city":"101010100","cityname":"北京","fctime":"202612310800","temp":"-1℃","tempn":"-12℃","weather":"晴"}};"""
        val root = Gson().fromJson(
            WeatherRepository.extractJsonObject(raw, "cityDZ101010100"),
            com.google.gson.JsonObject::class.java,
        )
        val info = Gson().fromJson(root.getAsJsonObject("weatherinfo"), com.qingjian.weather.data.DzData::class.java)
        assertEquals("-1℃", info.temp)
        assertEquals("-12℃", info.tempn)
    }

    @Test
    fun parseAlarmResponseWithBracesInsideString() {
        val raw = """var alarmDZ101010100 ={"w":[{"w5":"森林火险","w7":"蓝色","w9":"请勿携带火种进山入林 {严禁违规动火}","w13":"北京市发布森林火险蓝色预警"}]};"""
        val json = WeatherRepository.extractJsonObject(raw, "alarmDZ101010100")
        val obj = Gson().fromJson(json, com.google.gson.JsonObject::class.java)
        val alarms = Gson().fromJson<List<AlarmData>>(
            obj.getAsJsonArray("w"),
            object : com.google.gson.reflect.TypeToken<List<AlarmData>>() {}.type,
        )
        assertEquals(1, alarms.size)
        assertEquals("蓝色", alarms[0].w7)
        assertTrue(alarms[0].w9.contains("严禁违规动火"))
    }

    @Test
    fun parseCitySearchJsonp() {
        val raw = """([{"ref":"101020100~shanghai~上海~Shanghai~上海~Shanghai~21~200000~SH~上海"}])"""
        val json = WeatherRepository.extractJsonArray(raw)
        assertTrue(json.contains("101020100"))
        assertTrue(json.contains("上海"))
    }

    @Test
    fun weatherRequestCarriesFetchMetadataHeaders() {
        val req = WeatherRepository.weatherRequest("https://d1.weather.com.cn/sk_2d/101010100.html")
        assertEquals("document", req.header("Sec-Fetch-Dest"))
        assertEquals("navigate", req.header("Sec-Fetch-Mode"))
        assertEquals("none", req.header("Sec-Fetch-Site"))
        assertEquals("https://www.weather.com.cn/", req.header("Referer"))
    }
}
