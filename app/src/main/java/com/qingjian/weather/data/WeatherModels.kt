package com.qingjian.weather.data

/** 中国天气网实况（d1.weather.com.cn/sk_2d/{cityId}.html -> var dataSK） */
data class SkData(
    val city: String = "",
    val cityname: String = "",
    val temp: String = "",
    val WD: String = "",
    val WS: String = "",
    val SD: String = "",
    val qy: String = "",
    val njd: String = "",
    val time: String = "",
    val aqi: String = "",
    val weather: String = "",
    val weathercode: String = "",
    val date: String = "",
)

/** 当日高低温与天气（d1.weather.com.cn/dingzhi/{cityId}.html -> var cityDZ{cityId}） */
data class DzData(
    val temp: String = "",
    val tempn: String = "",
    val weather: String = "",
    val weathercode: String = "",
    val weathercoden: String = "",
    val wd: String = "",
    val ws: String = "",
    val fctime: String = "",
)

/** 气象预警（alarmDZ{cityId}.w[]） */
data class AlarmData(
    val w5: String = "",
    val w7: String = "",
    val w8: String = "",
    val w9: String = "",
    val w13: String = "",
)

/** 逐小时预报（wap_180h -> var fc180.jh[]） */
data class HourlyData(
    val ja: String = "",
    val jb: String = "",
    val je: String = "",
    val jf: String = "",
    val jg: String = "",
    val jj: String = "",
)

/** 多日预报（weixinfc -> var fc.f[]） */
data class ForecastData(
    val fa: String = "",
    val fb: String = "",
    val fc: String = "",
    val fd: String = "",
    val fe: String = "",
    val ff: String = "",
    val fg: String = "",
    val fh: String = "",
    val fk: String = "",
    val fn: String = "",
    val fi: String = "",
    val fj: String = "",
)

/** 供 App 与桌面小组件共享的完整天气快照 */
data class WeatherSnapshot(
    val cityId: String = "101010100",
    val sk: SkData = SkData(),
    val dz: DzData = DzData(),
    val alarms: List<AlarmData> = emptyList(),
    val hourly: List<HourlyData> = emptyList(),
    val forecast: List<ForecastData> = emptyList(),
    val fetchedAt: Long = 0L,
) {
    val highTemp: Int? get() = dz.temp.removeSuffix("℃").removeSuffix("°").toIntOrNull()
    val lowTemp: Int? get() = dz.tempn.removeSuffix("℃").removeSuffix("°").toIntOrNull()
    val currentTemp: Float? get() = sk.temp.toFloatOrNull()
}

/** 城市搜索结果 */
data class CityResult(
    val name: String,
    val cityId: String,
    val province: String = "",
)
