package com.qingjian.weather.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.CoroutineWorker
import com.qingjian.weather.data.WeatherCache
import com.qingjian.weather.data.WeatherRepository
import java.util.concurrent.TimeUnit

/** 后台拉取中国天气网数据并同步刷新桌面小组件 */
class WeatherRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    private val cache = WeatherCache(appContext)
    private val repository = WeatherRepository()

    override suspend fun doWork(): Result {
        val cityIds = (listOf(cache.selectedCityId) + cache.cityIds).distinct().take(3)
        var succeeded = 0
        for (cityId in cityIds) {
            runCatching { repository.fetchSnapshot(cityId) }
                .onSuccess { snapshot ->
                    cache.saveSnapshot(snapshot)
                    succeeded++
                }
        }
        return if (succeeded > 0) {
            WeatherWidgetProvider.refreshAllWidgets(applicationContext)
            Result.success()
        } else {
            // 失败时保留缓存，桌面小组件继续显示上次成功获取的天气
            Result.retry()
        }
    }

    companion object {
        private const val ONE_TIME_NAME = "qingjian_weather_refresh_once"
        private const val PERIODIC_NAME = "qingjian_weather_refresh_periodic"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(ONE_TIME_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun schedulePeriodic(context: Context, intervalMinutes: Int = 30) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(
                intervalMinutes.toLong(), TimeUnit.MINUTES,
            ).setConstraints(constraints).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
