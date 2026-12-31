package com.qingjian.weather.data

import com.qingjian.weather.R

enum class WeatherKind {
    SUNNY, PARTLY, CLOUDY, FOG, RAIN, SNOW, THUNDER
}

/** 中国天气网天气代码映射与设计系统色板 */
object WeatherCode {
    /** weathercode（d00 / n01 / 02 等）-> 天气类别 */
    fun from(code: String?): WeatherKind {
        val digits = code?.trim().orEmpty()
            .replace(Regex("^[dnDN]"), "")
            .takeWhile { it.isDigit() }
        val n = digits.toIntOrNull() ?: 0
            return when {
                n == 0 -> WeatherKind.SUNNY
                n == 1 -> WeatherKind.PARTLY
                n == 2 -> WeatherKind.CLOUDY
                n == 4 -> WeatherKind.THUNDER
                n in 3..12 || n in 21..25 -> WeatherKind.RAIN
                n in 13..17 || n in 26..28 -> WeatherKind.SNOW
                n in 18..20 || n in 29..32 || n == 49 || n in 53..58 -> WeatherKind.FOG
                else -> WeatherKind.PARTLY
            }
    }

    /** 桌面小组件使用的矢量图标（RemoteViews 只支持资源 ID） */
    fun widgetIcon(kind: WeatherKind): Int = when (kind) {
        WeatherKind.SUNNY -> R.drawable.ic_weather_sunny
        WeatherKind.PARTLY -> R.drawable.ic_weather_partly
        WeatherKind.CLOUDY -> R.drawable.ic_weather_cloudy
        WeatherKind.FOG -> R.drawable.ic_weather_fog
        WeatherKind.RAIN -> R.drawable.ic_weather_rain
        WeatherKind.SNOW -> R.drawable.ic_weather_snow
        WeatherKind.THUNDER -> R.drawable.ic_weather_thunder
    }

    /** 天空渐变起止色（清透天光设计系统，与原型一致） */
    fun skyColors(kind: WeatherKind): Pair<Int, Int> = when (kind) {
        WeatherKind.SUNNY -> 0xFF2E8BE8.toInt() to 0xFF8FD6F7.toInt()
        WeatherKind.PARTLY -> 0xFF3F7FD1.toInt() to 0xFF9ACBEF.toInt()
        WeatherKind.CLOUDY -> 0xFF6E8AA6.toInt() to 0xFFB9CBD9.toInt()
        WeatherKind.RAIN -> 0xFF3F6489.toInt() to 0xFF8FAFC7.toInt()
        WeatherKind.SNOW -> 0xFF739BC2.toInt() to 0xFFDCEAF5.toInt()
        WeatherKind.FOG -> 0xFF7893AC.toInt() to 0xFFC4D4DF.toInt()
        WeatherKind.THUNDER -> 0xFF3A5478.toInt() to 0xFF8BA4BE.toInt()
    }

    fun label(code: String?): String = when (from(code)) {
        WeatherKind.SUNNY -> "晴"
        WeatherKind.PARTLY -> "多云"
        WeatherKind.CLOUDY -> "阴"
        WeatherKind.FOG -> "雾 / 霾"
        WeatherKind.RAIN -> "雨"
        WeatherKind.SNOW -> "雪"
        WeatherKind.THUNDER -> "雷阵雨"
    }
}

fun aqiLevel(aqi: String?): Pair<String, Int> {
    val v = aqi?.toIntOrNull() ?: return "--" to 0xFF8296AB.toInt()
    return when {
        v <= 50 -> "优" to 0xFF2FA97B.toInt()
        v <= 100 -> "良" to 0xFF8CB829.toInt()
        v <= 150 -> "轻度污染" to 0xFFF59E0B.toInt()
        v <= 200 -> "中度污染" to 0xFFE88A3C.toInt()
        else -> "重度污染" to 0xFFE5484D.toInt()
    }
}
