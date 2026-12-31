# 晴见天气 · Android

一款面向长辈与日常通勤的安卓天气 App：直连中国天气网公开数据，**不打开 App 也能在桌面首页看到实时天气**，支持 GPS 定位推荐当前位置天气、标准 / 大字版可配置字号、首页左滑右滑切换收藏城市。

## 功能一览

| 功能 | 说明 |
| --- | --- |
| 桌面首页天气小组件 | `AppWidgetProvider` 提供 4×2 / 2×2 / 4×1 三种规格，`WorkManager` 每 30 分钟刷新；断网时读取 SharedPreferences 缓存兜底 |
| 中国天气网实时数据 | 实况 `sk_2d`、今日高低温与预警 `dingzhi`、逐小时 `wap_180h`、15 天预报 `weixinfc`、城市搜索 `toy1.weather.com.cn/search` |
| GPS 定位与天气推荐 | 系统 `LocationManager` 单次定位（GPS → 网络 → 最近有效位置，12 秒超时，不依赖 Google Play 服务）；离线 `assets/city_coords.json` 含 3240 个中国天气网城市坐标，WGS-84 → GCJ-02 转换 + Haversine 最近气象站匹配；按温度、天气现象、风力、AQI、预警与未来 6 小时降水生成穿衣 / 出行 / 空气建议 |
| 标准 / 大字版字号 | 设置 → 显示与刷新 → 字号大小；默认大字版，App 界面与桌面小组件即时同步，无需重启或重新添加小组件 |
| 左右滑动切换城市 | 首页左滑 / 右滑切换已收藏城市，天空渐变与全部卡片整页跟随；底部圆点、页码与 44dp 左右箭头方便长辈点按；选中城市与桌面小组件同步 |
| GitHub 自动更新 | 每次打开 App 访问 `releases/latest` 检查新版本，发现后自动下载 APK 并弹出安装确认；设置页可关闭自动更新或手动检查，收藏城市与设置保留 |
| 温度单位与刷新频率 | 摄氏 / 华氏切换，15 分钟 / 30 分钟 / 1 小时 / 仅手动 |

## 技术栈

- Kotlin + Jetpack Compose（Material 3）、`HorizontalPager`
- `AppWidgetProvider` + `RemoteViews` + `WorkManager`
- OkHttp + Gson + Kotlin Coroutines + ViewModel / StateFlow
- `compileSdk / targetSdk = 37`，`minSdk = 26`，Gradle 9.1.0 + AGP 9.0.0 + Kotlin Compose 2.2.20

## 构建

```bash
# 命令行（需要 JDK 17+ 与 Android SDK platform 37）
./gradlew assembleDebug testDebugUnitTest
# Windows
gradlew.bat assembleDebug testDebugUnitTest
```

产物：`app/build/outputs/apk/debug/app-debug.apk`；仓库 `release/qingjian-weather-debug.apk` 与 GitHub Release 附件均提供最新可安装 APK。
工程内置 `app/keystore/debug.keystore`，使本地编译与 GitHub Actions 构建使用同一调试签名，更新安装不会被系统判定为签名冲突。

也可直接用 Android Studio 打开本目录运行到模拟器或真机。

## 设计系统「清透天光」

情绪：清透、轻盈、可信。主色由天气现象驱动天空渐变，信息卡片用高透白 + 1px 细描边保持空气感，大字号极细数字承载温度。

| Token | 值 | 用途 |
| --- | --- | --- |
| 主强调色 | `#1E88E5` | 选中态、进度条、主要按钮 |
| 卡片底色 | `#FFFFFF` | 信息卡片 |
| 页面底色 | `#F3F7FC` | 内容区渐变终点 |
| 警示色 | `#E5484D` | 错误与高风险预警 |
| 成功色 | `#2EAF7D` | 定位成功提示 |
| 描边 | `#E2EAF2` | 卡片 1px 细描边 |
| 字阶（标准） | 80 / 18 / 13 / 11.5 sp | 主温 / 标题 / 正文 / 辅助 |
| 大字版换算 | 基准 ×1.32，下限 14sp；主温 ×1.10 | 长辈模式 |
| 圆角 | 12 / 16 / 18 / 24 dp | 标签、横幅、卡片 |
| 触控目标 | ≥ 44 × 44 dp | 图标按钮热区 |

完整可点击原型与设计系统见 [`docs/晴见天气-高保真原型.html`](docs/晴见天气-高保真原型.html)，双击即可在浏览器离线打开。

## 中国天气网接口说明

CDN 会校验浏览器 Fetch Metadata 请求头，`WeatherRepository` 中必须携带：

```
User-Agent: Mozilla/5.0 ...
Referer: https://www.weather.com.cn/
Sec-Fetch-Dest: document
Sec-Fetch-Mode: navigate
Sec-Fetch-Site: none
Sec-Fetch-User: ?1
```

否则接口返回 403。本项目不含任何 API Key 或第三方付费服务。

## 如何更新到 GitHub

每次修改代码后，在项目根目录执行：

```bash
# Windows 可直接双击 scripts/update_github.bat，或运行：
python scripts/update_github.py "本次更新说明"
```

脚本会自动：递增 `versionCode` / `versionName` → 编译 APK 并运行单元测试 → 同步到 `release/qingjian-weather-debug.apk` → `git add -A` → `commit` → `push` → 创建对应 `vX.Y.Z` Release 并上传 APK。
用户打开 App 时即可自动发现新版本、下载并提示安装。若只想同步代码而不发新版，加 `--no-bump`：
`python scripts/update_github.py "说明" --no-bump`。

推送后 GitHub Actions 也会自动编译 APK 并运行单元测试，可在 Actions 页面下载最新构建产物。

手动方式等价命令：

```bash
git add -A
git commit -m "本次更新说明"
git push
gh release create vX.Y.Z release/qingjian-weather-debug.apk --title "晴见天气 vX.Y.Z" --notes "更新说明"
```

## 隐私与数据

仅在用户点击定位或开启自动定位时申请位置权限；定位结果只在本地用于匹配最近的中国天气网城市编码，不上传服务器。天气缓存与字号偏好保存在本机 SharedPreferences。
