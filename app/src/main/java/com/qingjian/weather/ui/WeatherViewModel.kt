package com.qingjian.weather.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qingjian.weather.data.CityResult
import com.qingjian.weather.data.WeatherCache
import com.qingjian.weather.data.WeatherRepository
import com.qingjian.weather.data.WeatherSnapshot
import com.qingjian.weather.location.CityLocator
import com.qingjian.weather.location.GpsLocator
import com.qingjian.weather.location.LocatedCity
import com.qingjian.weather.widget.WeatherRefreshWorker
import com.qingjian.weather.widget.WeatherWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WeatherUiState(
    val cached: Map<String, WeatherSnapshot> = emptyMap(),
    val cityIds: List<String> = listOf(WeatherCache.DEFAULT_CITY),
    val selectedCityId: String = WeatherCache.DEFAULT_CITY,
    val loading: Boolean = false,
    val error: String? = null,
    val useFahrenheit: Boolean = false,
    val refreshMinutes: Int = 30,
    val searchResults: List<CityResult> = emptyList(),
    val searchHint: String? = null,
    val searching: Boolean = false,
    val locatedCity: LocatedCity? = null,
    val locating: Boolean = false,
    val locationError: String? = null,
    val locationNotice: String? = null,
    val autoLocate: Boolean = true,
    val largeText: Boolean = true,
    val requestLocationPermission: Boolean = false,
) {
    val current: WeatherSnapshot? get() = cached[selectedCityId]
    val locatedSnapshot: WeatherSnapshot? get() = locatedCity?.let { cached[it.cityId] }
}

class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val cache = WeatherCache(application)
    private val repository = WeatherRepository()
    private val gpsLocator = GpsLocator(application)
    private val cityLocator = CityLocator(application)

    private val _uiState = MutableStateFlow(
        WeatherUiState(
            cached = cache.snapshots,
            cityIds = cache.cityIds,
            selectedCityId = cache.selectedCityId,
            useFahrenheit = cache.useFahrenheit,
            refreshMinutes = cache.refreshMinutes,
            locatedCity = cache.locatedCity,
            autoLocate = cache.autoLocate,
            largeText = cache.largeText,
        )
    )
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    init {
        val current = cache.snapshot(cache.selectedCityId)
        if (current == null || System.currentTimeMillis() - current.fetchedAt > cache.refreshMinutes * 60_000L) {
            refresh()
        }
        // 首次进入或定位结果过期时，若已授权则后台自动定位并推荐当前位置天气
        val located = cache.locatedCity
        val stale = located == null || System.currentTimeMillis() - located.matchedAt > 30 * 60_000L
        if (cache.autoLocate && gpsLocator.hasPermission() && stale) {
            locate()
        }
    }

    fun refresh() = viewModelScope.launch {
        _uiState.update { it.copy(loading = true, error = null) }
        runCatching { repository.fetchSnapshot(_uiState.value.selectedCityId) }
            .onSuccess { snapshot ->
                cache.saveSnapshot(snapshot)
                _uiState.update { it.copy(cached = cache.snapshots, loading = false) }
                WeatherWidgetProvider.refreshAllWidgets(getApplication())
            }
            .onFailure { e ->
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = e.message ?: "天气服务暂时不可用，已保留上次缓存",
                    )
                }
            }
    }

    /** 用户点击定位：已授权直接定位，否则通知界面申请运行时权限 */
    fun requestLocate() {
        if (gpsLocator.hasPermission()) {
            locate()
        } else {
            _uiState.update { it.copy(requestLocationPermission = true, locationError = null) }
        }
    }

    fun consumePermissionRequest() = _uiState.update { it.copy(requestLocationPermission = false) }

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) locate()
        else _uiState.update {
            it.copy(
                locating = false,
                locationError = "未获得定位权限。请在「设置 → 应用权限」中允许「仅使用期间」获取位置，即可推荐当前位置天气。",
            )
        }
    }

    fun locate() = viewModelScope.launch {
        _uiState.update { it.copy(locating = true, locationError = null, locationNotice = null) }
        runCatching {
            val fix = gpsLocator.currentFix()
            val address = cityLocator.reverseAddress(fix)
            val located = cityLocator.nearest(fix, address)
            val snapshot = repository.fetchSnapshot(located.cityId)
            located to snapshot
        }.onSuccess { (located, snapshot) ->
            cache.saveSnapshot(snapshot)
            cache.locatedCity = located
            val auto = cache.autoLocate
            if (auto) {
                cache.selectedCityId = located.cityId
                if (located.cityId !in cache.cityIds) cache.cityIds = cache.cityIds + located.cityId
            }
            val distance = if (located.distanceKm < 1f) {
                "${kotlin.math.round(located.distanceKm * 1000).toInt()} m"
            } else String.format("%.1f km", located.distanceKm)
            _uiState.update {
                it.copy(
                    cached = cache.snapshots,
                    cityIds = cache.cityIds,
                    selectedCityId = if (auto) located.cityId else it.selectedCityId,
                    locatedCity = located,
                    locating = false,
                    locationError = null,
                    locationNotice = "已定位到 ${located.name} · 距你 $distance",
                )
            }
            WeatherWidgetProvider.refreshAllWidgets(getApplication())
        }.onFailure { e ->
            _uiState.update {
                it.copy(
                    locating = false,
                    locationError = e.message ?: "定位失败，请检查系统定位开关后重试",
                )
            }
        }
    }

    fun dismissLocationNotice() = _uiState.update { it.copy(locationNotice = null) }

    fun selectCity(cityId: String) {
        cache.selectedCityId = cityId
        _uiState.update { it.copy(selectedCityId = cityId) }
        refresh()
    }

    /** 左右滑动切换收藏城市：即时同步桌面小组件，仅在该城市缓存过期时重新请求 */
    fun swipeToCity(cityId: String) {
        if (cityId !in cache.cityIds || cityId == cache.selectedCityId) return
        cache.selectedCityId = cityId
        _uiState.update { it.copy(selectedCityId = cityId) }
        WeatherWidgetProvider.refreshAllWidgets(getApplication())
        val snap = cache.snapshot(cityId)
        if (snap == null || System.currentTimeMillis() - snap.fetchedAt > cache.refreshMinutes * 60_000L) {
            refresh()
        }
    }

    fun addCity(result: CityResult) {
        val ids = (cache.cityIds + result.cityId).distinct()
        cache.cityIds = ids
        cache.selectedCityId = result.cityId
        _uiState.update {
            it.copy(cityIds = ids, selectedCityId = result.cityId, searchResults = emptyList())
        }
        refresh()
    }

    fun removeCity(cityId: String) {
        val ids = cache.cityIds.filter { it != cityId }
        if (ids.isEmpty()) return
        cache.cityIds = ids
        val selected = if (cache.selectedCityId == cityId) ids.first() else cache.selectedCityId
        cache.selectedCityId = selected
        _uiState.update { it.copy(cityIds = ids, selectedCityId = selected) }
        if (selected != cityId) WeatherWidgetProvider.refreshAllWidgets(getApplication())
    }

    fun setUseFahrenheit(enabled: Boolean) {
        cache.useFahrenheit = enabled
        _uiState.update { it.copy(useFahrenheit = enabled) }
        WeatherWidgetProvider.refreshAllWidgets(getApplication())
    }

    fun setRefreshMinutes(minutes: Int) {
        cache.refreshMinutes = minutes
        _uiState.update { it.copy(refreshMinutes = minutes) }
        WeatherRefreshWorker.schedulePeriodic(getApplication(), minutes)
    }

    fun setAutoLocate(enabled: Boolean) {
        cache.autoLocate = enabled
        _uiState.update { it.copy(autoLocate = enabled) }
        if (enabled && gpsLocator.hasPermission()) {
            val located = cache.locatedCity
            if (located == null || System.currentTimeMillis() - located.matchedAt > 30 * 60_000L) locate()
        }
    }

    /** 切换标准字号 / 长辈大字版，并同步刷新桌面小组件 */
    fun setLargeText(enabled: Boolean) {
        cache.largeText = enabled
        _uiState.update { it.copy(largeText = enabled) }
        WeatherWidgetProvider.refreshAllWidgets(getApplication())
    }

    fun search(query: String) = viewModelScope.launch {
        val q = query.trim()
        if (q.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList(), searchHint = null, searching = false) }
            return@launch
        }
        _uiState.update { it.copy(searching = true) }
        runCatching { repository.searchCities(q) }
            .onSuccess { list ->
                _uiState.update {
                    it.copy(
                        searching = false,
                        searchResults = list,
                        searchHint = if (list.isEmpty()) "没有找到「$q」，请检查城市名或城市编码" else null,
                    )
                }
            }
            .onFailure {
                _uiState.update {
                    it.copy(searching = false, searchResults = emptyList(), searchHint = "城市搜索服务暂时不可用")
                }
            }
    }

    fun dismissError() = _uiState.update { it.copy(error = null) }
}
