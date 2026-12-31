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
import com.qingjian.weather.update.AppUpdater
import com.qingjian.weather.update.UpdateInfo
import com.qingjian.weather.widget.WeatherRefreshWorker
import com.qingjian.weather.widget.WeatherWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class UpdateStatus { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, ERROR }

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
    val autoUpdate: Boolean = true,
    val currentVersion: String = "1.0.0",
    val updateStatus: UpdateStatus = UpdateStatus.IDLE,
    val updateInfo: UpdateInfo? = null,
    val updateProgress: Int = 0,
    val updateMessage: String? = null,
    val requestInstallPermission: Boolean = false,
) {
    val current: WeatherSnapshot? get() = cached[selectedCityId]
    val locatedSnapshot: WeatherSnapshot? get() = locatedCity?.let { cached[it.cityId] }
}

class WeatherViewModel(application: Application) : AndroidViewModel(application) {
    private val cache = WeatherCache(application)
    private val repository = WeatherRepository()
    private val gpsLocator = GpsLocator(application)
    private val cityLocator = CityLocator(application)
    private var downloadedApk: File? = null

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
            autoUpdate = cache.autoUpdate,
            currentVersion = AppUpdater.currentVersion(application),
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
        // 每次打开 App 自动访问 GitHub 检查是否有新版本，发现后自动下载安装包
        checkForUpdate()
    }

    /** 检查 GitHub 最新 Release；manual=true 时忽略节流、忽略「稍后」记录 */
    fun checkForUpdate(manual: Boolean = false) = viewModelScope.launch {
        if (!manual && !cache.autoUpdate) return@launch
        val now = System.currentTimeMillis()
        if (!manual && now - cache.lastUpdateCheckAt < 5 * 60_000L) return@launch
        _uiState.update { it.copy(updateStatus = UpdateStatus.CHECKING, updateMessage = null) }
        val result = withContext(Dispatchers.IO) {
            runCatching { AppUpdater.check(getApplication()) }
        }
        result.onSuccess { info ->
            cache.lastUpdateCheckAt = System.currentTimeMillis()
            if (info == null) {
                _uiState.update {
                    it.copy(
                        updateStatus = UpdateStatus.UP_TO_DATE,
                        updateInfo = null,
                        updateMessage = "当前已是最新版本 v${it.currentVersion}",
                    )
                }
            } else if (!manual && info.version == cache.dismissedVersion) {
                _uiState.update { it.copy(updateStatus = UpdateStatus.IDLE, updateInfo = null) }
            } else {
                cache.dismissedVersion = null
                _uiState.update {
                    it.copy(
                        updateStatus = UpdateStatus.AVAILABLE,
                        updateInfo = info,
                        updateMessage = "发现新版本 v${info.version}",
                    )
                }
                if (cache.autoUpdate) downloadUpdate(info)
            }
        }.onFailure { e ->
            _uiState.update {
                it.copy(
                    updateStatus = UpdateStatus.ERROR,
                    updateMessage = e.message ?: "检查更新失败，请稍后重试",
                )
            }
        }
    }

    /** 下载新版本 APK；完成后由界面弹出安装确认 */
    fun downloadUpdate(info: UpdateInfo? = _uiState.value.updateInfo) {
        if (info == null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(updateStatus = UpdateStatus.DOWNLOADING, updateInfo = info, updateProgress = 0, updateMessage = null)
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    AppUpdater.download(getApplication(), info) { percent ->
                        launch(Dispatchers.Main) {
                            _uiState.update { s -> s.copy(updateProgress = percent) }
                        }
                    }
                }
            }
            result.onSuccess { file ->
                downloadedApk = file
                _uiState.update {
                    it.copy(
                        updateStatus = UpdateStatus.READY,
                        updateInfo = info,
                        updateProgress = 100,
                        updateMessage = "新版本 v${info.version} 已下载完成",
                    )
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        updateStatus = UpdateStatus.ERROR,
                        updateMessage = e.message ?: "下载失败，请检查网络后重试",
                    )
                }
            }
        }
    }

    /** 调起系统安装器；Android 8+ 需先允许「安装未知应用」 */
    fun installUpdate() {
        val apk = downloadedApk
        val context = getApplication<android.app.Application>()
        if (apk == null || !apk.exists()) {
            downloadUpdate()
            return
        }
        if (!AppUpdater.canInstall(context)) {
            _uiState.update { it.copy(requestInstallPermission = true) }
            return
        }
        runCatching { AppUpdater.install(context, apk) }.onFailure {
            _uiState.update { it.copy(updateStatus = UpdateStatus.ERROR, updateMessage = "无法打开系统安装器，请重试") }
        }
    }

    fun consumeInstallPermissionRequest() = _uiState.update { it.copy(requestInstallPermission = false) }

    /** 用户点「稍后」：记住该版本，本次会话不再自动弹窗 */
    fun dismissUpdate() {
        val version = _uiState.value.updateInfo?.version
        if (version != null) cache.dismissedVersion = version
        _uiState.update { it.copy(updateStatus = UpdateStatus.IDLE, updateInfo = null) }
    }

    fun setAutoUpdate(enabled: Boolean) {
        cache.autoUpdate = enabled
        _uiState.update { it.copy(autoUpdate = enabled) }
        if (enabled) checkForUpdate(manual = true)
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
