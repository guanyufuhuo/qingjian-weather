package com.qingjian.weather.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 中国天气网公开数据接口仓库。
 *
 * 实测说明（2026-12）：d1.weather.com.cn 的 CDN 边缘会校验浏览器 Fetch Metadata
 * 请求头，仅设置 UA / Referer 会返回 403；补齐 Sec-Fetch-* 后可稳定返回 200。
 */
class WeatherRepository(
    private val client: OkHttpClient = defaultClient(),
    private val gson: Gson = Gson(),
) {

    suspend fun fetchSnapshot(cityId: String): WeatherSnapshot = withContext(Dispatchers.IO) {
        val ts = System.currentTimeMillis()
        coroutineScope {
            val skDeferred = async { getText("https://d1.weather.com.cn/sk_2d/$cityId.html?_=$ts") }
            val dzDeferred = async { runCatching { getText("https://d1.weather.com.cn/dingzhi/$cityId.html?_=$ts") }.getOrNull() }
            val fcDeferred = async { runCatching { getText("https://d1.weather.com.cn/weixinfc/$cityId.html?_=$ts") }.getOrNull() }
            val hourlyDeferred = async { runCatching { getText("https://d1.weather.com.cn/wap_180h/$cityId.html?_=$ts") }.getOrNull() }

            val skText = skDeferred.await()
            val sk = gson.fromJson(extractJsonObject(skText, "dataSK"), SkData::class.java)

            val dzText = dzDeferred.await()
            val dz = if (dzText != null) {
                runCatching {
                    val dzRoot = gson.fromJson(extractJsonObject(dzText, "cityDZ$cityId"), JsonObject::class.java)
                    val info = dzRoot.getAsJsonObject("weatherinfo") ?: dzRoot
                    gson.fromJson(info, DzData::class.java)
                }.getOrDefault(DzData())
            } else DzData()

            val alarms = if (dzText != null) {
                runCatching {
                    val obj = gson.fromJson(extractJsonObject(dzText, "alarmDZ$cityId"), JsonObject::class.java)
                    val listType = object : TypeToken<List<AlarmData>>() {}.type
                    gson.fromJson<List<AlarmData>>(obj.getAsJsonArray("w"), listType) ?: emptyList()
                }.getOrDefault(emptyList())
            } else emptyList()

            val forecast = fcDeferred.await()?.let { text ->
                runCatching {
                    val obj = gson.fromJson(extractJsonObject(text, "fc"), JsonObject::class.java)
                    val listType = object : TypeToken<List<ForecastData>>() {}.type
                    gson.fromJson<List<ForecastData>>(obj.getAsJsonArray("f"), listType) ?: emptyList()
                }.getOrDefault(emptyList())
            } ?: emptyList()

            val hourly = hourlyDeferred.await()?.let { text ->
                runCatching {
                    val obj = gson.fromJson(extractJsonObject(text, "fc180"), JsonObject::class.java)
                    val listType = object : TypeToken<List<HourlyData>>() {}.type
                    gson.fromJson<List<HourlyData>>(obj.getAsJsonArray("jh"), listType) ?: emptyList()
                }.getOrDefault(emptyList())
            } ?: emptyList()

            WeatherSnapshot(
                cityId = cityId,
                sk = sk,
                dz = dz,
                alarms = alarms,
                hourly = hourly,
                forecast = forecast,
                fetchedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun searchCities(keyword: String): List<CityResult> = withContext(Dispatchers.IO) {
        val url = "https://toy1.weather.com.cn/search?cityname=" +
            URLEncoder.encode(keyword.trim(), "UTF-8") + "&_=${System.currentTimeMillis()}"
        val text = getText(url)
        val arrayJson = extractJsonArray(text)
        val type = object : TypeToken<List<JsonObject>>() {}.type
        val rows: List<JsonObject> = gson.fromJson(arrayJson, type) ?: return@withContext emptyList()
        rows.mapNotNull { row ->
            val ref = row.get("ref")?.asString ?: return@mapNotNull null
            val parts = ref.split("~")
            if (parts.size < 3) return@mapNotNull null
            CityResult(name = parts[2], cityId = parts[0])
        }.distinctBy { it.cityId }
    }

    private fun getText(url: String): String {
        val request = weatherRequest(url)
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw WeatherException("中国天气网返回 HTTP ${response.code}")
            }
            val body = response.body ?: throw WeatherException("响应内容为空")
            val bytes = body.bytes()
            return String(bytes, Charsets.UTF_8)
        }
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        fun weatherRequest(url: String): Request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
            .header("Referer", "https://www.weather.com.cn/")
            .header("Accept", "*/*")
            .header("Sec-Fetch-Dest", "document")
            .header("Sec-Fetch-Mode", "navigate")
            .header("Sec-Fetch-Site", "none")
            .header("Sec-Fetch-User", "?1")
            .build()

        /** 从 `var dataSK = {...};` 形式的 JS 文本中稳健抽取 JSON 对象 */
        fun extractJsonObject(source: String, varName: String): String {
            val marker = Regex("var\\s+" + Regex.escape(varName) + "\\s*=")
            val match = marker.find(source) ?: throw WeatherException("未找到变量 $varName")
            val start = source.indexOf('{', match.range.last + 1)
            if (start < 0) throw WeatherException("变量 $varName 不是 JSON 对象")
            return sliceBalanced(source, start, '{', '}')
        }

        fun extractJsonArray(source: String): String {
            val start = source.indexOf('[')
            if (start < 0) throw WeatherException("未找到 JSON 数组")
            return sliceBalanced(source, start, '[', ']')
        }

        /** 按括号配对截取，跳过字符串字面量中的括号与转义字符 */
        private fun sliceBalanced(source: String, start: Int, open: Char, close: Char): String {
            var depth = 0
            var inString = false
            var escaped = false
            for (i in start until source.length) {
                val ch = source[i]
                if (inString) {
                    when {
                        escaped -> escaped = false
                        ch == '\\' -> escaped = true
                        ch == '"' -> inString = false
                    }
                    continue
                }
                when (ch) {
                    '"' -> inString = true
                    open -> depth++
                    close -> {
                        depth--
                        if (depth == 0) return source.substring(start, i + 1)
                    }
                }
            }
            throw WeatherException("JSON 括号未闭合")
        }
    }
}

class WeatherException(message: String) : Exception(message)
