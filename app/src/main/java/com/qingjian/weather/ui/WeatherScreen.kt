package com.qingjian.weather.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.qingjian.weather.data.AdviceTone
import com.qingjian.weather.data.AlarmData
import com.qingjian.weather.data.CityResult
import com.qingjian.weather.data.ForecastData
import com.qingjian.weather.data.HourlyData
import com.qingjian.weather.data.WeatherAdvice
import com.qingjian.weather.data.WeatherCache
import com.qingjian.weather.data.WeatherCode
import com.qingjian.weather.data.WeatherKind
import com.qingjian.weather.data.WeatherSnapshot
import com.qingjian.weather.data.aqiLevel
import com.qingjian.weather.data.buildWeatherAdvice
import com.qingjian.weather.location.LocatedCity
import com.qingjian.weather.update.AppUpdater
import com.qingjian.weather.update.UpdateInfo
import kotlin.math.max
import kotlin.math.min

private tailrec fun findWindow(context: Context): Window? = when (context) {
    is Activity -> context.window
    is ContextWrapper -> findWindow(context.baseContext)
    else -> null
}

private enum class Tab { WEATHER, CITY, SETTINGS }

@Composable
fun WeatherScreen(vm: WeatherViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    var tab by remember { mutableStateOf(Tab.WEATHER) }
    var alarmSheet by remember { mutableStateOf<List<AlarmData>?>(null) }
    var widgetGuide by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val window = remember(context) { findWindow(context) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        vm.onLocationPermissionResult(result.values.any { it })
    }
    LaunchedEffect(state.requestLocationPermission) {
        if (state.requestLocationPermission) {
            vm.consumePermissionRequest()
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { vm.installUpdate() }
    LaunchedEffect(state.requestInstallPermission) {
        if (state.requestInstallPermission) {
            vm.consumeInstallPermissionRequest()
            installPermissionLauncher.launch(AppUpdater.installPermissionIntent(context))
        }
    }

    DisposableEffect(tab, window, state.current?.sk?.weathercode) {
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (tab == Tab.WEATHER) {
                val skyTop = WeatherCode.skyColors(WeatherCode.from(state.current?.sk?.weathercode)).first
                window.statusBarColor = Color(skyTop).toArgb()
                controller.isAppearanceLightStatusBars = false
            } else {
                window.statusBarColor = Color.White.toArgb()
                controller.isAppearanceLightStatusBars = true
            }
        }
        onDispose { }
    }

    QingJianWeatherTheme(largeText = state.largeText) {
    Scaffold(
        containerColor = WeatherTokens.Surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(
                containerColor = Color.White,
                tonalElevation = 0.dp,
            ) {
                val items = listOf(
                    Tab.WEATHER to "天气" to Icons.Filled.LocationOn,
                    Tab.CITY to "城市" to Icons.Filled.Search,
                    Tab.SETTINGS to "设置" to Icons.Filled.Settings,
                )
                items.forEach { (entry, icon) ->
                    val (target, label) = entry
                    NavigationBarItem(
                        selected = tab == target,
                        onClick = { tab = target },
                        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp)) },
                        label = { Text(label, fontSize = 11.5.textSp()) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = WeatherTokens.Accent,
                            selectedTextColor = WeatherTokens.Accent,
                            indicatorColor = Color.Transparent,
                            unselectedIconColor = WeatherTokens.TextTertiary,
                            unselectedTextColor = WeatherTokens.TextTertiary,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.WEATHER -> WeatherHome(
                    cityIds = state.cityIds,
                    snapshots = state.cached,
                    selectedCityId = state.selectedCityId,
                    loading = state.loading,
                    error = state.error,
                    useFahrenheit = state.useFahrenheit,
                    locatedCity = state.locatedCity,
                    locatedSnapshot = state.locatedSnapshot,
                    locating = state.locating,
                    locationError = state.locationError,
                    locationNotice = state.locationNotice,
                    isCurrentSelected = state.locatedCity?.cityId == state.selectedCityId,
                    onLocate = vm::requestLocate,
                    onSelectLocated = vm::selectCity,
                    onSwipeToCity = vm::swipeToCity,
                    onDismissLocationNotice = vm::dismissLocationNotice,
                    onRefresh = vm::refresh,
                    onDismissError = vm::dismissError,
                    onOpenCities = { tab = Tab.CITY },
                    onOpenSettings = { tab = Tab.SETTINGS },
                    onOpenAlarms = { alarmSheet = it },
                )
                Tab.CITY -> CityPage(
                    state = state,
                    onSelect = { vm.selectCity(it); tab = Tab.WEATHER },
                    onAdd = { vm.addCity(it); tab = Tab.WEATHER },
                    onRemove = vm::removeCity,
                    onSearch = vm::search,
                    onLocate = { vm.requestLocate(); tab = Tab.WEATHER },
                    onBack = { tab = Tab.WEATHER },
                )
                Tab.SETTINGS -> SettingsPage(
                    useFahrenheit = state.useFahrenheit,
                    refreshMinutes = state.refreshMinutes,
                    autoLocate = state.autoLocate,
                    largeText = state.largeText,
                    locatedCity = state.locatedCity,
                    locating = state.locating,
                    autoUpdate = state.autoUpdate,
                    currentVersion = state.currentVersion,
                    updateStatus = state.updateStatus,
                    updateInfo = state.updateInfo,
                    updateProgress = state.updateProgress,
                    updateMessage = state.updateMessage,
                    onLargeTextChange = vm::setLargeText,
                    onUnitChange = vm::setUseFahrenheit,
                    onRefreshChange = vm::setRefreshMinutes,
                    onAutoLocateChange = vm::setAutoLocate,
                    onLocate = vm::requestLocate,
                    onAutoUpdateChange = vm::setAutoUpdate,
                    onCheckUpdate = { vm.checkForUpdate(manual = true) },
                    onDownloadUpdate = { vm.downloadUpdate() },
                    onInstallUpdate = vm::installUpdate,
                    onDismissUpdate = vm::dismissUpdate,
                    onWidgetGuide = { widgetGuide = true },
                    onBack = { tab = Tab.WEATHER },
                )
            }
        }
    }

    alarmSheet?.let { alarms ->
        AlertDialog(
            onDismissRequest = { alarmSheet = null },
            title = { Text("气象预警", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    alarms.forEach { a ->
                        Text(
                            "${a.w5}预警 · ${a.w7.ifBlank { "提示" }}",
                            fontWeight = FontWeight.Bold,
                            color = WeatherTokens.Warn,
                            fontSize = 14.textSp(),
                        )
                        Text(a.w8, color = WeatherTokens.TextTertiary, fontSize = 11.5.textSp())
                        Spacer(Modifier.height(6.dp))
                        Text(a.w9, fontSize = 13.textSp(), lineHeight = 21.textSp(), color = WeatherTokens.TextSecondary)
                        Spacer(Modifier.height(14.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { alarmSheet = null }) { Text("知道了") } },
        )
    }

    if (widgetGuide) {
        AlertDialog(
            onDismissRequest = { widgetGuide = false },
            title = { Text("把天气放到桌面首页", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "1. 在桌面空白处长按，或双指捏合进入编辑模式\n" +
                        "2. 选择「小组件 / Widgets」\n" +
                        "3. 找到「晴见天气」，拖到桌面首页\n" +
                        "4. 推荐 4×2 规格；不打开 App 也能看到实时天气，点击小组件可直达 App",
                    fontSize = 13.textSp(),
                    lineHeight = 22.5.textSp(),
                    color = WeatherTokens.TextSecondary,
                )
            },
            confirmButton = { TextButton(onClick = { widgetGuide = false }) { Text("知道了") } },
        )
    }

    val readyInfo = state.updateInfo
    if (state.updateStatus == UpdateStatus.READY && readyInfo != null) {
        val info = readyInfo
        AlertDialog(
            onDismissRequest = vm::dismissUpdate,
            title = {
                Text(
                    "发现新版本 v${info.version}",
                    fontSize = 16.textSp(),
                    fontWeight = FontWeight.Bold,
                    color = WeatherTokens.TextPrimary,
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "安装包已下载完成（${AppUpdater.formatSize(info.sizeBytes)}），点击「立即安装」即可更新。安装时会显示一次系统确认，不会清除你的收藏城市与设置。",
                        fontSize = 13.textSp(),
                        lineHeight = 21.textSp(),
                        color = WeatherTokens.TextSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        info.notes.take(260),
                        fontSize = 11.5.textSp(),
                        lineHeight = 19.textSp(),
                        color = WeatherTokens.TextTertiary,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = vm::installUpdate,
                    modifier = Modifier.height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WeatherTokens.Accent),
                ) { Text("立即安装", fontSize = 13.textSp()) }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissUpdate, modifier = Modifier.height(44.dp)) {
                    Text("稍后", fontSize = 13.textSp(), color = WeatherTokens.TextTertiary)
                }
            },
        )
    }
    }
}

@Composable
private fun WeatherHome(
    cityIds: List<String>,
    snapshots: Map<String, WeatherSnapshot>,
    selectedCityId: String,
    loading: Boolean,
    error: String?,
    useFahrenheit: Boolean,
    locatedCity: LocatedCity?,
    locatedSnapshot: WeatherSnapshot?,
    locating: Boolean,
    locationError: String?,
    locationNotice: String?,
    isCurrentSelected: Boolean,
    onLocate: () -> Unit,
    onSelectLocated: (String) -> Unit,
    onSwipeToCity: (String) -> Unit,
    onDismissLocationNotice: () -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onOpenCities: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAlarms: (List<AlarmData>) -> Unit,
) {
    val pages = cityIds.ifEmpty { listOf(WeatherCache.DEFAULT_CITY) }
    val initialPage = pages.indexOf(selectedCityId).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pages.size })
    val currentPage by remember { derivedStateOf { pagerState.currentPage } }

    // 左右滑到某页后，同步选中城市、桌面小组件与状态栏颜色
    LaunchedEffect(currentPage, pages) {
        val target = pages.getOrNull(currentPage)
        if (target != null && target != selectedCityId) onSwipeToCity(target)
    }
    // 从城市管理页 / GPS 定位切换城市时，页面同步滑到对应收藏城市
    LaunchedEffect(selectedCityId, pages) {
        val index = pages.indexOf(selectedCityId)
        if (index >= 0 && index != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(index)
        }
    }
    LaunchedEffect(pages.size) {
        if (pagerState.currentPage >= pages.size) {
            pagerState.scrollToPage((pages.size - 1).coerceAtLeast(0))
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
    ) { page ->
        WeatherCityPage(
            snapshot = snapshots[pages[page]],
            loading = loading,
            error = error,
            useFahrenheit = useFahrenheit,
            locatedCity = locatedCity,
            locatedSnapshot = locatedSnapshot,
            locating = locating,
            locationError = locationError,
            locationNotice = locationNotice,
            isCurrentSelected = isCurrentSelected,
            cityIndex = page,
            cityCount = pages.size,
            onLocate = onLocate,
            onSelectLocated = onSelectLocated,
            onPagerJump = { offset ->
                val target = (page + offset).coerceIn(0, pages.size - 1)
                if (target != page) {
                    onSwipeToCity(pages[target])
                }
            },
            onDismissLocationNotice = onDismissLocationNotice,
            onRefresh = onRefresh,
            onDismissError = onDismissError,
            onOpenCities = onOpenCities,
            onOpenSettings = onOpenSettings,
            onOpenAlarms = onOpenAlarms,
        )
    }
}

@Composable
private fun WeatherCityPage(
    snapshot: WeatherSnapshot?,
    loading: Boolean,
    error: String?,
    useFahrenheit: Boolean,
    locatedCity: LocatedCity?,
    locatedSnapshot: WeatherSnapshot?,
    locating: Boolean,
    locationError: String?,
    locationNotice: String?,
    isCurrentSelected: Boolean,
    cityIndex: Int,
    cityCount: Int,
    onLocate: () -> Unit,
    onSelectLocated: (String) -> Unit,
    onPagerJump: (Int) -> Unit,
    onDismissLocationNotice: () -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onOpenCities: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAlarms: (List<AlarmData>) -> Unit,
) {
    val kind = WeatherCode.from(snapshot?.sk?.weathercode)
    val (skyTop, skyBottom) = WeatherCode.skyColors(kind)
    val topBrush = Brush.verticalGradient(listOf(Color(skyTop), Color(skyBottom)))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // 天空区（顶部 42%）
        Column(
            Modifier
                .fillMaxWidth()
                .background(topBrush)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onOpenCities)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF7CF0C0)))
                    Spacer(Modifier.width(8.dp))
                    Text(snapshot?.sk?.cityname ?: "晴见天气", color = Color.White, fontSize = 17.textSp(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onLocate, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.MyLocation, "定位当前位置", tint = if (locating) Color.White.copy(alpha = 0.55f) else Color.White)
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.Settings, "设置", tint = Color.White)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                (snapshot?.sk?.date?.replace("(", " ")?.replace(")", "") ?: "正在获取天气") +
                    " · 实况 ${snapshot?.sk?.time ?: "--:--"}",
                color = Color.White.copy(alpha = 0.86f),
                fontSize = 11.5.textSp(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        snapshot?.sk?.temp?.let { formatTemp(it.toFloatOrNull(), useFahrenheit) } ?: "--°",
                        color = Color.White,
                        fontSize = 80.textSp(),
                        fontWeight = FontWeight.Light,
                        lineHeight = 86.textSp(),
                        letterSpacing = (-4).sp,
                    )
                }
                WeatherGlyph(kind, size = 80.dp)
            }
            Text(
                snapshot?.sk?.weather?.ifBlank { WeatherCode.label(snapshot?.sk?.weathercode) } ?: "获取中",
                color = Color.White,
                fontSize = 18.textSp(),
                fontWeight = FontWeight.SemiBold,
            )
            val high = snapshot?.highTemp?.let { formatTemp(it.toFloat(), useFahrenheit) } ?: "--°"
            val low = snapshot?.lowTemp?.let { formatTemp(it.toFloat(), useFahrenheit) } ?: "--°"
            Text("最高 $high · 最低 $low · ${feelText(snapshot?.sk?.temp)}", color = Color.White.copy(alpha = 0.9f), fontSize = 13.textSp(), modifier = Modifier.padding(top = 4.dp))
            val sk = snapshot?.sk
            Text(
                "${sk?.WD.orEmpty()} ${sk?.WS.orEmpty()}  |  湿度 ${sk?.SD.orEmpty()}  |  气压 ${sk?.qy.orEmpty()} hPa",
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 11.5.textSp(),
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onRefresh)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Filled.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    if (loading) "正在从中国天气网获取…" else "更新于 ${sk?.time ?: "--:--"} · 点击刷新",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.5.textSp(),
                )
            }
            CityPagerIndicator(cityIndex = cityIndex, cityCount = cityCount, onJump = onPagerJump)
            Spacer(Modifier.height(6.dp))
        }

        // 内容卡片区
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFFE8F2FA), Color(0xFFF3F7FC))))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(4.dp)),
                    color = WeatherTokens.Accent,
                    trackColor = WeatherTokens.Accent.copy(alpha = 0.14f),
                )
            }
            if (locationNotice != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(WeatherTokens.Success.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.MyLocation, null, tint = WeatherTokens.Success, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(locationNotice, fontSize = 11.5.textSp(), color = WeatherTokens.Success, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismissLocationNotice, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, null, tint = WeatherTokens.Success, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (error != null) {
                StatusCard(
                    text = "$error（已保留上次缓存，桌面小组件不受影响）",
                    action = "重试",
                    onAction = onRefresh,
                    onDismiss = onDismissError,
                )
            }
            val alarms = snapshot?.alarms.orEmpty()
            if (alarms.isNotEmpty()) {
                val a = alarms.first()
                val isBlue = a.w7.contains("蓝")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isBlue) Color(0xFF2976D6) else WeatherTokens.Warn)
                        .clickable { onOpenAlarms(alarms) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Warning, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.w13.ifBlank { "${a.w5}预警" }, color = Color.White, fontSize = 13.textSp(), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("共 ${alarms.size} 条气象预警 · 点击查看详细内容", color = Color.White.copy(alpha = 0.9f), fontSize = 11.5.textSp())
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White)
                }
                Spacer(Modifier.height(12.dp))
            }
            LocationRecommendCard(
                locatedCity = locatedCity,
                locatedSnapshot = locatedSnapshot,
                locating = locating,
                locationError = locationError,
                useFahrenheit = useFahrenheit,
                isCurrentSelected = isCurrentSelected,
                onLocate = onLocate,
                onSelectLocated = onSelectLocated,
            )
            if (snapshot == null) {
                GlassCard {
                    Text("暂无天气数据", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("点击下方「刷新」从中国天气网获取实时天气，或到「城市」添加关注城市。", fontSize = 12.textSp(), color = WeatherTokens.TextSecondary)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(containerColor = WeatherTokens.Accent)) {
                        Text("立即获取天气")
                    }
                }
            } else {
                HourlyCard(snapshot.hourly, useFahrenheit)
                ForecastCard(snapshot.forecast, useFahrenheit)
                MetricsCard(snapshot, useFahrenheit)
                LifeCard(snapshot)
                Text(
                    "数据来源：中国天气网 weather.com.cn · 观测时间 ${snapshot.sk.time}",
                    fontSize = 10.5.textSp(),
                    color = WeatherTokens.TextTertiary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun CityPagerIndicator(
    cityIndex: Int,
    cityCount: Int,
    onJump: (Int) -> Unit,
) {
    if (cityCount <= 1) return
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        IconButton(onClick = { onJump(-1) }, modifier = Modifier.size(44.dp)) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                "上一个收藏城市",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until cityCount) {
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (i == cityIndex) 8.dp else 5.dp)
                        .clip(CircleShape)
                        .background(
                            if (i == cityIndex) Color.White else Color.White.copy(alpha = 0.45f),
                        ),
                )
            }
        }
        Text(
            "${cityIndex + 1}/$cityCount",
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 11.textSp(),
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        IconButton(onClick = { onJump(1) }, modifier = Modifier.size(44.dp)) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                "下一个收藏城市",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
    Text(
        "左右滑动切换收藏城市",
        color = Color.White.copy(alpha = 0.78f),
        fontSize = 10.5.textSp(),
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = WeatherTokens.Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, WeatherTokens.Hairline),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun StatusCard(text: String, action: String, onAction: () -> Unit, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFE5484D).copy(alpha = 0.11f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = WeatherTokens.Danger, fontSize = 11.5.textSp(), lineHeight = 18.textSp(), modifier = Modifier.weight(1f))
        TextButton(onClick = onAction) { Text(action, color = WeatherTokens.Danger, fontSize = 11.5.textSp()) }
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Close, null, tint = WeatherTokens.Danger, modifier = Modifier.size(16.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun LocationRecommendCard(
    locatedCity: LocatedCity?,
    locatedSnapshot: WeatherSnapshot?,
    locating: Boolean,
    locationError: String?,
    useFahrenheit: Boolean,
    isCurrentSelected: Boolean,
    onLocate: () -> Unit,
    onSelectLocated: (String) -> Unit,
) {
    when {
        locating -> GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = WeatherTokens.Accent)
                Spacer(Modifier.width(10.dp))
                Text("正在获取 GPS 定位…", fontWeight = FontWeight.SemiBold, fontSize = 13.textSp())
            }
            Spacer(Modifier.height(8.dp))
            Text("将当前坐标匹配到中国天气网最近的气象站，并生成所在位置的天气建议。", fontSize = 11.5.textSp(), color = WeatherTokens.TextSecondary)
        }

        locationError != null -> GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocationOn, null, tint = WeatherTokens.Danger, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("定位未成功", fontWeight = FontWeight.SemiBold, fontSize = 13.textSp(), color = WeatherTokens.Danger)
            }
            Spacer(Modifier.height(6.dp))
            Text(locationError, fontSize = 11.5.textSp(), lineHeight = 20.textSp(), color = WeatherTokens.TextSecondary)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onLocate, colors = ButtonDefaults.buttonColors(containerColor = WeatherTokens.Accent)) {
                Text("重新获取定位", fontSize = 11.5.textSp())
            }
        }

        locatedCity != null -> {
            val advice: WeatherAdvice? = locatedSnapshot?.let { buildWeatherAdvice(it) }
            GlassCard {
                SectionTitle("当前位置天气推荐", "GPS 定位 · 离线匹配气象站")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(WeatherTokens.Accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.MyLocation, null, tint = WeatherTokens.Accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            locatedCity.address ?: locatedCity.name,
                            fontSize = 14.textSp(),
                            fontWeight = FontWeight.Bold,
                            color = WeatherTokens.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    locatedSnapshot?.sk?.temp?.let {
                        Text(formatTemp(it.toFloatOrNull(), useFahrenheit), fontSize = 21.textSp(), fontWeight = FontWeight.Medium, color = WeatherTokens.Accent)
                    }
                    IconButton(onClick = onLocate, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Filled.Refresh, "重新定位", tint = WeatherTokens.Accent)
                    }
                }
                val distance = if (locatedCity.distanceKm < 1f) {
                    "${(locatedCity.distanceKm * 1000).toInt()} 米"
                } else String.format("%.1f 公里", locatedCity.distanceKm)
                val accuracy = if (locatedCity.accuracyMeters > 0) " · 定位精度 ${locatedCity.accuracyMeters.toInt()} 米" else ""
                Text(
                    "匹配 ${locatedCity.name} · 距你 $distance$accuracy",
                    fontSize = 10.5.textSp(),
                    color = WeatherTokens.TextTertiary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (advice != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(advice.headline, fontSize = 13.textSp(), fontWeight = FontWeight.SemiBold, color = WeatherTokens.TextPrimary, lineHeight = 21.textSp())
                    Spacer(Modifier.height(4.dp))
                    Text(advice.summary, fontSize = 11.5.textSp(), color = WeatherTokens.TextSecondary, lineHeight = 20.textSp())
                    Spacer(Modifier.height(12.dp))
                    advice.chips.forEach { chip ->
                        val toneColor = when (chip.tone) {
                            AdviceTone.GOOD -> WeatherTokens.Success
                            AdviceTone.WARN -> WeatherTokens.Warn
                            AdviceTone.DANGER -> WeatherTokens.Danger
                            AdviceTone.INFO -> WeatherTokens.Accent
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.85f))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .padding(bottom = 8.dp),
                        ) {
                            Text(chip.title, fontSize = 13.textSp(), fontWeight = FontWeight.Bold, color = toneColor)
                            Text(
                                chip.detail,
                                fontSize = 11.5.textSp(),
                                lineHeight = 18.textSp(),
                                color = WeatherTokens.TextSecondary,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text("正在获取该位置的实况与建议…", fontSize = 11.5.textSp(), color = WeatherTokens.TextSecondary)
                }
                if (locatedSnapshot != null && !isCurrentSelected) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { onSelectLocated(locatedCity.cityId) }, modifier = Modifier.fillMaxWidth()) {
                        Text("切换到${locatedCity.name}完整天气 ›", fontSize = 11.5.textSp(), color = WeatherTokens.Accent)
                    }
                } else if (locatedSnapshot != null) {
                    Spacer(Modifier.height(4.dp))
                    Text("✓ 当前首页已显示该位置天气", fontSize = 11.5.textSp(), color = WeatherTokens.Success, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        else -> GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.MyLocation, null, tint = WeatherTokens.Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("开启 GPS 定位", fontSize = 13.textSp(), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text("获取当前位置，自动推荐所在位置的天气、穿衣与出行建议；坐标仅在本机匹配中国天气网城市编码。", fontSize = 11.5.textSp(), lineHeight = 20.textSp(), color = WeatherTokens.TextSecondary)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onLocate, colors = ButtonDefaults.buttonColors(containerColor = WeatherTokens.Accent)) {
                Icon(Icons.Filled.MyLocation, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("立即定位", fontSize = 11.5.textSp())
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 14.textSp(), color = WeatherTokens.TextPrimary)
        Text(subtitle, fontSize = 10.5.textSp(), color = WeatherTokens.TextTertiary, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun HourlyCard(hourly: List<HourlyData>, useFahrenheit: Boolean) {
    GlassCard {
        SectionTitle("逐小时预报", "未来 12 小时")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            val startIndex = hourly.indexOfFirst { it.jf.length >= 10 && it.jf.substring(8, 10) >= "09" }.let { if (it < 0) 0 else it }
            var i = startIndex
            while (i < hourly.size && i < startIndex + 36) {
                val item = hourly[i]
                val isNow = i == startIndex
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .width(78.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isNow) WeatherTokens.Accent.copy(alpha = 0.10f) else Color.Transparent)
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                ) {
                    Text(
                        if (isNow) "现在" else item.jf.substring(8, 10) + ":00",
                        fontSize = 11.5.textSp(),
                        fontWeight = FontWeight.SemiBold,
                        color = if (isNow) WeatherTokens.Accent else WeatherTokens.TextSecondary,
                    )
                    WeatherGlyph(WeatherCode.from(item.ja), size = 32.dp)
                    Text(
                        formatTemp(item.jb.toFloatOrNull(), useFahrenheit),
                        fontSize = 14.textSp(),
                        fontWeight = FontWeight.SemiBold,
                        color = WeatherTokens.TextPrimary,
                    )
                    Text(
                        if ((item.jg.toIntOrNull() ?: 0) > 0) "降水 ${item.jg}%" else "",
                        fontSize = 10.5.textSp(),
                        color = WeatherTokens.Accent,
                    )
                }
                i += 3
            }
        }
    }
}

@Composable
private fun ForecastCard(forecast: List<ForecastData>, useFahrenheit: Boolean) {
    val days = forecast.drop(1).take(7)
    GlassCard {
        SectionTitle("7 天预报", "点击展开风力与降水")
        days.forEachIndexed { index, d ->
            var expanded by remember(index) { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 10.dp),
            ) {
                val lo = d.fd.toIntOrNull() ?: 0
                val hi = d.fc.toIntOrNull() ?: 0
                val min = days.minOf { it.fd.toIntOrNull() ?: 0 }
                val max = days.maxOf { it.fc.toIntOrNull() ?: 0 }
                val span = max(max - min, 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(62.dp)) {
                        Text(if (index == 0) "今天" else d.fj, fontSize = 13.textSp(), fontWeight = FontWeight.SemiBold)
                        Text(d.fi, fontSize = 10.5.textSp(), color = WeatherTokens.TextTertiary)
                    }
                    WeatherGlyph(WeatherCode.from(d.fa), size = 30.dp)
                    Text(
                        WeatherCode.label(d.fa) + if (d.fa != d.fb) "转${WeatherCode.label(d.fb)}" else "",
                        fontSize = 11.5.textSp(),
                        color = WeatherTokens.TextSecondary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text(formatTemp(d.fd.toFloatOrNull(), useFahrenheit), fontSize = 11.5.textSp(), color = WeatherTokens.TextTertiary)
                    Box(
                        Modifier
                            .padding(horizontal = 6.dp)
                            .width(44.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF7CC4F5), Color(0xFFF6C177), Color(0xFFF08A5D)))),
                    ) {
                        Box(
                            Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = ((lo - min).toFloat() / span * 36).dp)
                                .width(max(((hi - lo).toFloat() / span * 44), 10f).dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF56B4F0), Color(0xFFF5A623)))),
                        )
                    }
                    Text(formatTemp(d.fc.toFloatOrNull(), useFahrenheit), fontSize = 13.textSp(), fontWeight = FontWeight.SemiBold)
                }
                if (expanded) {
                    Text(
                        "白天 ${d.fe} ${d.fg} · 夜间 ${d.ff} ${d.fh}\n湿度参考 ${d.fn}% · 降水概率 ${d.fk}%",
                        fontSize = 11.5.textSp(),
                        lineHeight = 20.textSp(),
                        color = WeatherTokens.TextSecondary,
                        modifier = Modifier.padding(start = 62.dp, top = 8.dp),
                    )
                }
            }
            if (index < days.lastIndex) HorizontalDivider(color = Color(0x14000000))
        }
    }
}

@Composable
private fun MetricsCard(s: WeatherSnapshot, useFahrenheit: Boolean) {
    val (aqiLabel, aqiColor) = aqiLevel(s.sk.aqi)
    GlassCard {
        SectionTitle("空气与气象指标", "AQI 更新于 ${s.sk.time}")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricBox("湿度", s.sk.SD, "", Modifier.weight(1f))
            MetricBox("风速", s.sk.WS, "", Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricBox("气压", s.sk.qy, "hPa", Modifier.weight(1f))
            MetricBox("能见度", s.sk.njd, "", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("空气质量", fontSize = 11.5.textSp(), fontWeight = FontWeight.SemiBold, color = WeatherTokens.TextSecondary)
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF4CC38A), Color(0xFFF5C451), Color(0xFFF08A5D), Color(0xFFE5484D)))),
            )
            Spacer(Modifier.width(10.dp))
            Text("$aqiLabel ${s.sk.aqi}", fontSize = 11.5.textSp(), fontWeight = FontWeight.Bold, color = Color(aqiColor))
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color(0x80FFFFFF)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, fontSize = 11.5.textSp(), color = WeatherTokens.TextSecondary)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value.ifBlank { "--" }, fontSize = 18.textSp(), fontWeight = FontWeight.SemiBold, color = WeatherTokens.TextPrimary)
            if (unit.isNotBlank()) {
                Spacer(Modifier.width(3.dp))
                Text(unit, fontSize = 11.5.textSp(), color = WeatherTokens.TextSecondary)
            }
        }
    }
}

@Composable
private fun LifeCard(s: WeatherSnapshot) {
    val t = s.sk.temp.toFloatOrNull() ?: 10f
    val cloth = when {
        t <= -5 -> "厚羽绒服 + 保暖内搭，注意防风护颈"
        t <= 8 -> "厚外套或轻羽绒，早晚加围巾"
        t <= 18 -> "夹克或薄毛衣，早晚温差明显"
        else -> "轻薄长袖，午后注意防晒"
    }
    val kind = WeatherCode.from(s.sk.weathercode)
    val sport = when (kind) {
        WeatherKind.RAIN, WeatherKind.THUNDER -> "路面湿滑，建议改为室内运动"
        WeatherKind.FOG -> "能见度偏低，不建议户外长跑"
        else -> "空气通透，适合慢跑与户外散步"
    }
    GlassCard {
        SectionTitle("今日生活建议", "依据当前天气生成")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AdviceRow("穿衣", cloth)
            AdviceRow("运动", sport)
        }
    }
}

@Composable
private fun AdviceRow(label: String, detail: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x80FFFFFF))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, fontSize = 13.textSp(), fontWeight = FontWeight.Bold, color = WeatherTokens.Accent, modifier = Modifier.width(56.dp))
        Text(detail, fontSize = 11.5.textSp(), lineHeight = 18.textSp(), color = WeatherTokens.TextPrimary, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CityPage(
    state: WeatherUiState,
    onSelect: (String) -> Unit,
    onAdd: (CityResult) -> Unit,
    onRemove: (String) -> Unit,
    onSearch: (String) -> Unit,
    onLocate: () -> Unit,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize().statusBarsPadding().background(WeatherTokens.Surface)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Text("‹", fontSize = 22.5.textSp(), color = WeatherTokens.TextPrimary)
            }
            Text("城市管理", fontSize = 17.textSp(), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(44.dp))
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; onSearch(it) },
            placeholder = { Text("搜索城市，如 杭州 / 成都", fontSize = 13.textSp()) },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = WeatherTokens.TextTertiary) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedIndicatorColor = WeatherTokens.Accent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        )
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (query.isBlank()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(WeatherTokens.Accent.copy(alpha = 0.10f))
                            .clickable(onClick = onLocate)
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.MyLocation, null, tint = WeatherTokens.Accent, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("定位当前位置并推荐天气", fontSize = 13.textSp(), fontWeight = FontWeight.Bold, color = WeatherTokens.Accent)
                            Text(
                                state.locatedCity?.let { "上次匹配：${it.address ?: it.name}" } ?: "使用 GPS 匹配中国天气网最近气象站",
                                fontSize = 10.5.textSp(),
                                color = WeatherTokens.TextSecondary,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = WeatherTokens.Accent)
                    }
                    Spacer(Modifier.height(12.dp))
                }
                item { Text("已关注城市 · 点击切换", fontSize = 11.5.textSp(), fontWeight = FontWeight.Bold, color = WeatherTokens.TextTertiary, modifier = Modifier.padding(vertical = 8.dp)) }
                if (state.cityIds.isEmpty()) {
                    item {
                        Text("还没有关注城市，请在上方搜索添加。", fontSize = 13.textSp(), color = WeatherTokens.TextSecondary, modifier = Modifier.padding(24.dp))
                    }
                }
                items(state.cityIds, key = { it }) { id ->
                    val s = state.cached[id]
                    val selected = id == state.selectedCityId
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp)).clickable { onSelect(id) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(
                            if (selected) 1.5.dp else 0.dp,
                            if (selected) WeatherTokens.Accent else Color.Transparent,
                        ),
                        elevation = CardDefaults.cardElevation(0.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    (s?.sk?.cityname ?: "加载中…") +
                                        (if (selected) " · 当前" else "") +
                                        (if (id == state.locatedCity?.cityId) " · 定位" else ""),
                                    fontSize = 14.textSp(),
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) WeatherTokens.Accent else WeatherTokens.TextPrimary,
                                )
                                Text(
                                    "${s?.sk?.weather.orEmpty()} · ${s?.sk?.WD.orEmpty()} ${s?.sk?.WS.orEmpty()}" +
                                        if (!s?.alarms.isNullOrEmpty()) " · 有预警" else "",
                                    fontSize = 11.5.textSp(),
                                    color = WeatherTokens.TextSecondary,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                            Text(
                                s?.sk?.temp?.let { formatTemp(it.toFloatOrNull(), state.useFahrenheit) } ?: "--°",
                                fontSize = 21.textSp(),
                                fontWeight = FontWeight.Medium,
                            )
                            if (state.cityIds.size > 1) {
                                IconButton(onClick = { onRemove(id) }, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Filled.Delete, "删除城市", tint = WeatherTokens.TextTertiary)
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    Text(
                        if (state.searching) "正在搜索中国天气网城市编码…" else "搜索结果 · ${state.searchResults.size} 个",
                        fontSize = 11.5.textSp(),
                        fontWeight = FontWeight.Bold,
                        color = WeatherTokens.TextTertiary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                if (state.searchHint != null) {
                    item { Text(state.searchHint!!, fontSize = 13.textSp(), color = WeatherTokens.TextSecondary, modifier = Modifier.padding(16.dp)) }
                }
                items(state.searchResults.take(30), key = { it.cityId }) { city ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp)).clickable { onAdd(city) },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(0.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(city.name, fontSize = 13.textSp(), modifier = Modifier.weight(1f))
                            Text(city.cityId, fontSize = 11.5.textSp(), color = WeatherTokens.TextTertiary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(
    useFahrenheit: Boolean,
    refreshMinutes: Int,
    autoLocate: Boolean,
    largeText: Boolean,
    locatedCity: LocatedCity?,
    locating: Boolean,
    autoUpdate: Boolean,
    currentVersion: String,
    updateStatus: UpdateStatus,
    updateInfo: UpdateInfo?,
    updateProgress: Int,
    updateMessage: String?,
    onLargeTextChange: (Boolean) -> Unit,
    onUnitChange: (Boolean) -> Unit,
    onRefreshChange: (Int) -> Unit,
    onAutoLocateChange: (Boolean) -> Unit,
    onLocate: () -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onWidgetGuide: () -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).background(WeatherTokens.Surface).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) { Text("‹", fontSize = 22.5.textSp(), color = WeatherTokens.TextPrimary) }
            Text("设置", fontSize = 17.textSp(), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text("显示与刷新", fontSize = 11.5.textSp(), fontWeight = FontWeight.Bold, color = WeatherTokens.TextTertiary)
        Spacer(Modifier.height(8.dp))
        GlassCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("字号大小", fontSize = 13.textSp(), fontWeight = FontWeight.SemiBold)
                    Text("同步桌面小组件", fontSize = 10.5.textSp(), color = WeatherTokens.TextTertiary, modifier = Modifier.padding(top = 2.dp))
                }
                listOf(false to "标准", true to "大字版").forEach { (large, label) ->
                    TextButton(
                        onClick = { onLargeTextChange(large) },
                        colors = ButtonDefaults.textButtonColors(contentColor = if (largeText == large) WeatherTokens.Accent else WeatherTokens.TextTertiary),
                    ) { Text(label, fontSize = 11.5.textSp(), fontWeight = FontWeight.SemiBold) }
                }
            }
            HorizontalDivider(color = Color(0x12000000))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("温度单位", fontSize = 13.textSp(), modifier = Modifier.weight(1f))
                listOf(false to "℃ 摄氏", true to "℉ 华氏").forEach { (f, label) ->
                    TextButton(
                        onClick = { onUnitChange(f) },
                        colors = ButtonDefaults.textButtonColors(contentColor = if (useFahrenheit == f) WeatherTokens.Accent else WeatherTokens.TextTertiary),
                    ) { Text(label, fontSize = 11.5.textSp(), fontWeight = FontWeight.SemiBold) }
                }
            }
            HorizontalDivider(color = Color(0x12000000))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("后台刷新频率", fontSize = 13.textSp())
                Row {
                    listOf(15, 30, 60).forEach { m ->
                        TextButton(onClick = { onRefreshChange(m) }) {
                            Text(
                                "$m 分",
                                fontSize = 11.5.textSp(),
                                color = if (refreshMinutes == m) WeatherTokens.Accent else WeatherTokens.TextTertiary,
                                fontWeight = if (refreshMinutes == m) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
        Text("定位与当前位置推荐", fontSize = 11.5.textSp(), fontWeight = FontWeight.Bold, color = WeatherTokens.TextTertiary)
        Spacer(Modifier.height(8.dp))
        GlassCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("打开 App 自动定位", fontSize = 13.textSp(), fontWeight = FontWeight.SemiBold)
                    Text("自动切换到当前位置并推荐当地天气", fontSize = 11.5.textSp(), color = WeatherTokens.TextTertiary, modifier = Modifier.padding(top = 2.dp))
                }
                Switch(
                    checked = autoLocate,
                    onCheckedChange = onAutoLocateChange,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = WeatherTokens.Accent),
                )
            }
            HorizontalDivider(color = Color(0x12000000))
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("当前位置", fontSize = 13.textSp(), fontWeight = FontWeight.SemiBold)
                    Text(
                        locatedCity?.let { "${it.address ?: it.name} · 匹配 ${it.name}" } ?: "尚未定位",
                        fontSize = 11.5.textSp(),
                        color = WeatherTokens.TextSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                TextButton(onClick = onLocate) { Text(if (locating) "定位中…" else "重新定位", fontSize = 11.5.textSp(), color = WeatherTokens.Accent) }
            }
            HorizontalDivider(color = Color(0x12000000))
            Text(
                "GPS 坐标仅在本机用于匹配中国天气网官方城市编码（3240 个城市/区县），不上传至任何第三方地图或定位服务。",
                fontSize = 11.5.textSp(),
                lineHeight = 18.textSp(),
                color = WeatherTokens.TextTertiary,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Text("桌面小组件", fontSize = 11.5.textSp(), fontWeight = FontWeight.Bold, color = WeatherTokens.TextTertiary)
        Spacer(Modifier.height(8.dp))
        GlassCard {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onWidgetGuide).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("添加到桌面首页", fontSize = 13.textSp(), modifier = Modifier.weight(1f))
                Text("查看步骤 ›", fontSize = 11.5.textSp(), color = WeatherTokens.Accent)
            }
            HorizontalDivider(color = Color(0x12000000))
            Text(
                "不打开 App 也能在桌面看到实时温度、天气现象、高低温与预警。系统按周期刷新，断网时显示上次缓存。",
                fontSize = 11.5.textSp(),
                lineHeight = 20.textSp(),
                color = WeatherTokens.TextSecondary,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Text("版本与更新", fontSize = 11.5.textSp(), fontWeight = FontWeight.Bold, color = WeatherTokens.TextTertiary)
        Spacer(Modifier.height(8.dp))
        GlassCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自动检查并更新", fontSize = 13.textSp(), fontWeight = FontWeight.SemiBold)
                    Text("打开 App 时访问 GitHub 检查新版本", fontSize = 10.5.textSp(), color = WeatherTokens.TextTertiary, modifier = Modifier.padding(top = 2.dp))
                }
                Switch(
                    checked = autoUpdate,
                    onCheckedChange = onAutoUpdateChange,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = WeatherTokens.Accent),
                )
            }
            HorizontalDivider(color = Color(0x12000000))
            Spacer(Modifier.height(8.dp))
            Text(
                when (updateStatus) {
                    UpdateStatus.CHECKING -> "正在访问 GitHub 检查更新…"
                    UpdateStatus.DOWNLOADING -> "正在下载 v${updateInfo?.version ?: ""} · $updateProgress%"
                    UpdateStatus.READY -> "新版本 v${updateInfo?.version ?: ""} 已下载完成"
                    UpdateStatus.AVAILABLE -> "发现新版本 v${updateInfo?.version ?: ""}（${AppUpdater.formatSize(updateInfo?.sizeBytes ?: 0)}）"
                    UpdateStatus.UP_TO_DATE -> updateMessage ?: "当前已是最新版本"
                    UpdateStatus.ERROR -> updateMessage ?: "检查更新失败"
                    UpdateStatus.IDLE -> "当前版本 v$currentVersion"
                },
                fontSize = 12.textSp(),
                lineHeight = 19.textSp(),
                color = if (updateStatus == UpdateStatus.ERROR) WeatherTokens.Warn else WeatherTokens.TextSecondary,
            )
            if (updateStatus == UpdateStatus.CHECKING || updateStatus == UpdateStatus.DOWNLOADING) {
                Spacer(Modifier.height(8.dp))
                if (updateStatus == UpdateStatus.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { updateProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = WeatherTokens.Accent,
                        trackColor = Color(0x1A1E88E5),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = WeatherTokens.Accent,
                        trackColor = Color(0x1A1E88E5),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCheckUpdate, modifier = Modifier.height(44.dp)) {
                    Text(if (updateStatus == UpdateStatus.CHECKING) "检查中…" else "立即检查", fontSize = 11.5.textSp(), color = WeatherTokens.Accent)
                }
                when (updateStatus) {
                    UpdateStatus.AVAILABLE -> TextButton(onClick = onDownloadUpdate, modifier = Modifier.height(44.dp)) {
                        Text("下载更新", fontSize = 11.5.textSp(), color = WeatherTokens.Accent)
                    }
                    UpdateStatus.READY -> TextButton(onClick = onInstallUpdate, modifier = Modifier.height(44.dp)) {
                        Text("立即安装", fontSize = 11.5.textSp(), color = WeatherTokens.Accent)
                    }
                    UpdateStatus.ERROR -> TextButton(onClick = onDownloadUpdate, modifier = Modifier.height(44.dp)) {
                        Text("重新下载", fontSize = 11.5.textSp(), color = WeatherTokens.Accent)
                    }
                    else -> {}
                }
            }
            Text(
                "发现新版本会自动下载安装包；因 Android 系统安全限制，安装前需你确认一次系统提示，收藏城市与设置会保留。",
                fontSize = 11.5.textSp(),
                lineHeight = 18.textSp(),
                color = WeatherTokens.TextTertiary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Text("关于", fontSize = 11.5.textSp(), fontWeight = FontWeight.Bold, color = WeatherTokens.TextTertiary)
        Spacer(Modifier.height(8.dp))
        GlassCard {
            Text("晴见天气 v$currentVersion", fontSize = 13.textSp(), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "数据来源：中国天气网（weather.com.cn）公开数据接口，包含实况观测、逐小时预报、15 天预报与气象预警。\n可在「显示与刷新」切换标准字号或大字版，桌面小组件同步生效；字号仍跟随系统「显示 → 字体大小」缩放。",
                fontSize = 11.5.textSp(),
                lineHeight = 20.textSp(),
                color = WeatherTokens.TextSecondary,
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 自绘天气图形，与原型内联 SVG 保持同一视觉语言 */
@Composable
private fun WeatherGlyph(kind: WeatherKind, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = size.toPx()
        val s = w / 34f
        val sun = Color(0xFFFFC65C)
        val sunRay = Color(0xFFFFE08A)
        val cloud = Color(0xFFF4F9FF)
        val cloudEdge = Color(0xFFD7E6F5)
        fun cloudShape(offsetY: Float = 0f, scale: Float = 1f, tint: Color = cloud) {
            val cy = 20f * s + offsetY
            val r = 6.5f * s * scale
            drawCircle(tint, r, Offset(12f * s * scale, cy))
            drawCircle(tint, r * 1.18f, Offset(18f * s * scale, cy - 1.5f * s))
            drawCircle(tint, r * 0.95f, Offset(24f * s * scale, cy + 0.5f * s))
            drawRect(tint, topLeft = Offset(12f * s * scale, cy), size = androidx.compose.ui.geometry.Size(12f * s * scale, r))
        }
        when (kind) {
            WeatherKind.SUNNY -> {
                drawCircle(sun, 7f * s, Offset(17f * s, 17f * s))
                val rays = listOf(17f to 3.5f, 17f to 30.5f, 3.5f to 17f, 30.5f to 17f, 7.8f to 7.8f, 26.2f to 7.8f, 7.8f to 26.2f, 26.2f to 26.2f)
                rays.forEach { (x, y) -> drawLine(sunRay, Offset(x * s, y * s), Offset(17f * s + (x - 17f) * s * 0.72f, 17f * s + (y - 17f) * s * 0.72f), strokeWidth = 2 * s, cap = StrokeCap.Round) }
            }
            WeatherKind.PARTLY -> {
                drawCircle(sun, 5.8f * s, Offset(21f * s, 12f * s))
                drawLine(sunRay, Offset(21f * s, 3.5f * s), Offset(21f * s, 5.5f * s), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
                drawLine(sunRay, Offset(29.5f * s, 12f * s), Offset(27.5f * s, 12f * s), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
                cloudShape(offsetY = 5f * s, scale = 0.95f)
            }
            WeatherKind.CLOUDY -> {
                cloudShape(offsetY = -3f * s, scale = 0.85f, tint = Color(0xFFE9F2FB))
                cloudShape(offsetY = 4f * s, scale = 1f)
            }
            WeatherKind.FOG -> {
                cloudShape(offsetY = -4f * s, scale = 0.95f)
                drawLine(Color(0xFFC3D7E8), Offset(7f * s, 28f * s), Offset(27f * s, 28f * s), strokeWidth = 2 * s, cap = StrokeCap.Round)
                drawLine(Color(0xFFC3D7E8), Offset(10f * s, 31.5f * s), Offset(23f * s, 31.5f * s), strokeWidth = 2 * s, cap = StrokeCap.Round)
            }
            WeatherKind.RAIN, WeatherKind.THUNDER -> {
                cloudShape(offsetY = -2f * s, scale = 0.95f)
                listOf(12f, 17f, 22f).forEach { x ->
                    drawLine(Color(0xFF5FB2F2), Offset(x * s, 27f * s), Offset((x - 1.5f) * s, 31f * s), strokeWidth = 2.2f * s, cap = StrokeCap.Round)
                }
            }
            WeatherKind.SNOW -> {
                cloudShape(offsetY = -2f * s, scale = 0.95f)
                listOf(11f to 30f, 17f to 32f, 23f to 30f).forEach { (x, y) ->
                    drawCircle(Color(0xFF9FD3F7), 1.7f * s, Offset(x * s, y * s))
                }
            }
        }
    }
}

private fun formatTemp(celsius: Float?, fahrenheit: Boolean): String {
    if (celsius == null) return "--°"
    val v = if (fahrenheit) celsius * 9f / 5f + 32f else celsius
    val text = if (v == v.toInt().toFloat()) v.toInt().toString() else String.format("%.1f", v)
    return "$text°"
}

private fun feelText(temp: String?): String = when (temp?.toFloatOrNull()) {
    null -> "体感舒适"
    in Float.NEGATIVE_INFINITY..-5f -> "体感严寒"
    in -4.9f..5f -> "体感偏冷"
    in 5.1f..15f -> "体感清凉"
    in 15.1f..24f -> "体感舒适"
    else -> "体感偏热"
}
