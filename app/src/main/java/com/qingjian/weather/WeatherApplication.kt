package com.qingjian.weather

import android.app.Application
import com.qingjian.weather.data.WeatherCache
import com.qingjian.weather.widget.WeatherRefreshWorker

class WeatherApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val cache = WeatherCache(this)
        WeatherRefreshWorker.schedulePeriodic(this, cache.refreshMinutes)
    }
}
