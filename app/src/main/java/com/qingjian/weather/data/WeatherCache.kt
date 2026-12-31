package com.qingjian.weather.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.qingjian.weather.location.LocatedCity

/**
 * App 与桌面小组件共享的本地缓存。
 * 断网或接口异常时，桌面小组件仍展示最近一次成功获取的天气。
 */
class WeatherCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("qingjian_weather", Context.MODE_PRIVATE)
    private val gson = Gson()

    var snapshots: Map<String, WeatherSnapshot>
        get() {
            val json = prefs.getString(KEY_SNAPSHOTS, null) ?: return emptyMap()
            return runCatching {
                gson.fromJson<Map<String, WeatherSnapshot>>(json, object : TypeToken<Map<String, WeatherSnapshot>>() {}.type)
                    ?: emptyMap()
            }.getOrDefault(emptyMap())
        }
        set(value) = prefs.edit().putString(KEY_SNAPSHOTS, gson.toJson(value)).apply()

    var cityIds: List<String>
        get() = prefs.getString(KEY_CITIES, null)?.split(",")?.filter { it.isNotBlank() }
            ?: listOf(DEFAULT_CITY)
        set(value) = prefs.edit().putString(KEY_CITIES, value.joinToString(",")).apply()

    var selectedCityId: String
        get() = prefs.getString(KEY_SELECTED, DEFAULT_CITY) ?: DEFAULT_CITY
        set(value) = prefs.edit().putString(KEY_SELECTED, value).apply()

    var useFahrenheit: Boolean
        get() = prefs.getBoolean(KEY_FAHRENHEIT, false)
        set(value) = prefs.edit().putBoolean(KEY_FAHRENHEIT, value).apply()

    var refreshMinutes: Int
        get() = prefs.getInt(KEY_REFRESH_MINUTES, 30)
        set(value) = prefs.edit().putInt(KEY_REFRESH_MINUTES, value).apply()

    var autoLocate: Boolean
        get() = prefs.getBoolean(KEY_AUTO_LOCATE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_LOCATE, value).apply()

    /** 字号档位：true 为长辈大字版，false 为标准版；默认大字版 */
    var largeText: Boolean
        get() = prefs.getBoolean(KEY_LARGE_TEXT, true)
        set(value) = prefs.edit().putBoolean(KEY_LARGE_TEXT, value).apply()

    /** 打开 App 时自动从 GitHub 检查更新并下载新安装包 */
    var autoUpdate: Boolean
        get() = prefs.getBoolean(KEY_AUTO_UPDATE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_UPDATE, value).apply()

    /** 上次成功检查 GitHub 的时间戳，用于 5 分钟节流 */
    var lastUpdateCheckAt: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, value).apply()

    /** 用户选择「稍后」的版本，避免每次启动反复弹窗 */
    var dismissedVersion: String?
        get() = prefs.getString(KEY_DISMISSED_VERSION, null)
        set(value) = prefs.edit().apply {
            if (value == null) remove(KEY_DISMISSED_VERSION) else putString(KEY_DISMISSED_VERSION, value)
        }.apply()

    var locatedCity: LocatedCity?
        get() = prefs.getString(KEY_LOCATED_CITY, null)?.let {
            runCatching { gson.fromJson(it, LocatedCity::class.java) }.getOrNull()
        }
        set(value) = prefs.edit().apply {
            if (value == null) remove(KEY_LOCATED_CITY) else putString(KEY_LOCATED_CITY, gson.toJson(value))
        }.apply()

    fun snapshot(cityId: String): WeatherSnapshot? = snapshots[cityId]

    fun saveSnapshot(snapshot: WeatherSnapshot) {
        snapshots = snapshots.toMutableMap().apply { this[snapshot.cityId] = snapshot }
    }

    companion object {
        const val DEFAULT_CITY = "101010100" // 北京
        private const val KEY_SNAPSHOTS = "snapshots"
        private const val KEY_CITIES = "city_ids"
        private const val KEY_SELECTED = "selected_city"
        private const val KEY_FAHRENHEIT = "use_fahrenheit"
        private const val KEY_REFRESH_MINUTES = "refresh_minutes"
        private const val KEY_AUTO_LOCATE = "auto_locate"
        private const val KEY_LARGE_TEXT = "large_text"
        private const val KEY_LOCATED_CITY = "located_city"
        private const val KEY_AUTO_UPDATE = "auto_update"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check"
        private const val KEY_DISMISSED_VERSION = "dismissed_version"
    }
}
