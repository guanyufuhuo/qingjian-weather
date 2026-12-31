package com.qingjian.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.qingjian.weather.MainActivity
import com.qingjian.weather.R
import com.qingjian.weather.data.WeatherCache
import com.qingjian.weather.data.WeatherCode
import com.qingjian.weather.ui.largeTextSize
import android.util.TypedValue

/**
 * 桌面首页天气小组件。
 * 支持 4×2、2×2、4×1 三种规格；点击小组件直接打开 App。
 * 数据来自 App 与小组件共享的 WeatherCache，断网时显示上次成功结果。
 */
class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val cache = WeatherCache(context)
        for (id in appWidgetIds) {
            val options = runCatching { appWidgetManager.getAppWidgetOptions(id) }.getOrNull()
            updateWidget(context, appWidgetManager, id, options, cache)
        }
        val current = cache.snapshot(cache.selectedCityId)
        val stale = current == null || System.currentTimeMillis() - current.fetchedAt > cache.refreshMinutes * 60_000L
        if (stale) WeatherRefreshWorker.enqueue(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidget(context, appWidgetManager, appWidgetId, newOptions, WeatherCache(context))
    }

    companion object {
        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, WeatherWidgetProvider::class.java))
            val cache = WeatherCache(context)
            for (id in ids) {
                val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
                updateWidget(context, manager, id, options, cache)
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle?,
            cache: WeatherCache,
        ) {
            val minWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                ?.takeIf { it > 0 } ?: 310
            val minHeight = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                ?.takeIf { it > 0 } ?: 150
            val layoutRes = when {
                minHeight < 95 -> R.layout.widget_weather_4x1
                minWidth < 160 -> R.layout.widget_weather_2x2
                else -> R.layout.widget_weather_4x2
            }
            android.util.Log.d("WeatherWidget", "widget=$appWidgetId minW=$minWidth minH=$minHeight layout=$layoutRes")

            val views = RemoteViews(context.packageName, layoutRes)
            // 按「标准 / 大字版」配置动态设置字号，切换后无需重新添加小组件
            val large = cache.largeText
            fun font(id: Int, base: Float) =
                views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, if (large) largeTextSize(base) else base)
            when (layoutRes) {
                R.layout.widget_weather_4x2 -> {
                    font(R.id.widget_city, 13f); font(R.id.widget_alarm_badge, 10f)
                    font(R.id.widget_temp, 56f); font(R.id.widget_condition, 12f)
                    font(R.id.widget_updated, 10f); font(R.id.widget_range, 11f)
                }
                R.layout.widget_weather_2x2 -> {
                    font(R.id.widget_city, 13f); font(R.id.widget_alarm_badge, 9f)
                    font(R.id.widget_temp, 36f); font(R.id.widget_condition, 11f)
                    font(R.id.widget_range, 10f); font(R.id.widget_updated, 9f)
                }
                else -> {
                    font(R.id.widget_city, 12f); font(R.id.widget_alarm_badge, 9f)
                    font(R.id.widget_condition, 11f); font(R.id.widget_temp, 26f)
                    font(R.id.widget_range, 9f); font(R.id.widget_updated, 9f)
                }
            }
            val snapshot = cache.snapshot(cache.selectedCityId)
            val openApp = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)

            if (snapshot == null || snapshot.sk.cityname.isBlank()) {
                views.setTextViewText(R.id.widget_city, "晴见天气")
                views.setTextViewText(R.id.widget_temp, "--°")
                views.setTextViewText(R.id.widget_condition, "正在获取中国天气网数据…")
                views.setTextViewText(R.id.widget_range, "")
                views.setTextViewText(R.id.widget_updated, "轻点打开 App")
                views.setViewVisibility(R.id.widget_alarm_badge, android.view.View.GONE)
                views.setImageViewResource(R.id.widget_icon, R.drawable.ic_weather_partly)
            } else {
                val sk = snapshot.sk
                val temp = formatTemp(sk.temp.toFloatOrNull(), cache.useFahrenheit)
                val high = snapshot.highTemp?.let { formatTemp(it.toFloat(), cache.useFahrenheit) } ?: "--°"
                val low = snapshot.lowTemp?.let { formatTemp(it.toFloat(), cache.useFahrenheit) } ?: "--°"

                views.setTextViewText(R.id.widget_city, sk.cityname)
                views.setTextViewText(R.id.widget_temp, temp)
                views.setTextViewText(R.id.widget_condition, sk.weather.ifBlank { WeatherCode.label(sk.weathercode) })
                views.setTextViewText(R.id.widget_range, "最高 $high · 最低 $low")
                views.setTextViewText(R.id.widget_updated, "${sk.time.ifBlank { "--:--" }} 更新")
                views.setImageViewResource(
                    R.id.widget_icon,
                    WeatherCode.widgetIcon(WeatherCode.from(sk.weathercode)),
                )
                if (snapshot.alarms.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_alarm_badge, android.view.View.VISIBLE)
                    views.setTextViewText(R.id.widget_alarm_badge, "⚠ ${snapshot.alarms.size} 条预警")
                } else {
                    views.setViewVisibility(R.id.widget_alarm_badge, android.view.View.GONE)
                }
            }
            manager.updateAppWidget(appWidgetId, views)
        }

        private fun formatTemp(celsius: Float?, fahrenheit: Boolean): String {
            if (celsius == null) return "--°"
            val v = if (fahrenheit) celsius * 9f / 5f + 32f else celsius
            val rounded = if (v == v.toInt().toFloat()) v.toInt().toString() else String.format("%.1f", v)
            return "$rounded°"
        }
    }
}
