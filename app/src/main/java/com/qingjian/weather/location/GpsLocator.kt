package com.qingjian.weather.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val provider: String,
    val timestamp: Long,
)

class LocationUnavailableException(message: String) : Exception(message)

/**
 * 基于系统 LocationManager 的单次定位：不依赖 Google Play 服务，国内无 GMS 的真机同样可用。
 * 优先请求 GPS 实时定位，失败或超时后回退到网络定位，最后回退到最近一次有效定位。
 */
class GpsLocator(private val context: Context) {
    private val manager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hasPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    fun isGpsEnabled(): Boolean = runCatching {
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }.getOrDefault(false)

    suspend fun currentFix(timeoutMillis: Long = 12_000L): GpsFix = suspendCancellableCoroutine { cont ->
        if (!hasPermission()) {
            cont.resumeWithException(LocationUnavailableException("尚未获得定位权限"))
            return@suspendCancellableCoroutine
        }
        val providers = enabledProviders()
        if (providers.isEmpty()) {
            cont.resumeWithException(LocationUnavailableException("系统定位服务未开启，请下拉状态栏打开「位置信息」"))
            return@suspendCancellableCoroutine
        }

        var finished = false
        var cleanup: () -> Unit = {}
        var timeoutTask = Runnable { }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                cleanup()
                if (cont.isActive) cont.resume(location.toFix())
            }

            @Deprecated("Deprecated by platform", ReplaceWith("onLocationChanged(location)"))
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        cleanup = {
            if (!finished) {
                finished = true
                mainHandler.removeCallbacks(timeoutTask)
                runCatching { manager.removeUpdates(listener) }
            }
        }

        timeoutTask = Runnable {
            cleanup()
            val last = lastKnown(providers)
            if (last != null) {
                if (cont.isActive) cont.resume(last.toFix())
            } else if (cont.isActive) {
                cont.resumeWithException(LocationUnavailableException("暂时无法获取 GPS 信号，请到室外或打开系统定位重试"))
            }
        }
        cont.invokeOnCancellation { cleanup() }

        // 逐个尝试可用 provider（GPS 优先），避免只开网络定位时拿不到 fix
        var requested = false
        for (provider in providers) {
            try {
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                requested = true
                break
            } catch (_: SecurityException) {
                // 当前 coarse 权限不足以使用该 provider，继续尝试下一个
            } catch (_: IllegalArgumentException) {
                // provider 已关闭，继续尝试下一个
            }
        }
        if (!requested) {
            val last = lastKnown(providers)
            if (last != null) cont.resume(last.toFix())
            else cont.resumeWithException(LocationUnavailableException("定位服务不可用，请检查系统定位权限"))
            return@suspendCancellableCoroutine
        }
        mainHandler.postDelayed(timeoutTask, timeoutMillis)
    }

    private fun enabledProviders(): List<String> {
        val all = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
        val order = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused")
        return order.filter { it in all }
    }

    private fun lastKnown(providers: List<String>): Location? {
        if (!hasPermission()) return null
        val now = System.currentTimeMillis()
        return providers.mapNotNull { p ->
            runCatching { manager.getLastKnownLocation(p) }.getOrNull()
        }
            .filter { it.time > now - 30 * 60_000L }
            .maxByOrNull { it.time }
    }

    private fun Location.toFix() = GpsFix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracy,
        provider = provider ?: "gps",
        timestamp = if (time > 0) time else System.currentTimeMillis(),
    )
}
