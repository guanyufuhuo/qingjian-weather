package com.qingjian.weather.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 字号档位：由设置页控制，切换后全界面即时重组 */
val LocalLargeText = staticCompositionLocalOf { true }

/**
 * 标准版基准字号 → 大字版字号的换算规则。
 * 辅助文字抬高到 14sp 下限，正文约放大 1.32 倍，超大温度字仅温和放大避免过度占屏。
 */
fun largeTextSize(base: Float): Float = when {
    base >= 60f -> base * 1.10f
    base >= 50f -> base * 1.14f
    else -> maxOf(14f, base * 1.32f)
}

@Composable
fun Int.textSp(): TextUnit = (if (LocalLargeText.current) largeTextSize(toFloat()) else toFloat()).sp

@Composable
fun Float.textSp(): TextUnit = (if (LocalLargeText.current) largeTextSize(this) else this).sp

@Composable
fun Double.textSp(): TextUnit = (if (LocalLargeText.current) largeTextSize(toFloat()) else toFloat()).sp

/** 清透天光设计系统 token（与高保真原型一致） */
object WeatherTokens {
    val SkyClearTop = Color(0xFF2E8BE8)
    val SkyClearBottom = Color(0xFF8FD6F7)
    val TextPrimary = Color(0xFF14263D)
    val TextSecondary = Color(0xFF516880)
    val TextTertiary = Color(0xFF8296AB)
    val Accent = Color(0xFF1E88E5)
    val Warn = Color(0xFFF59E0B)
    val Danger = Color(0xFFE5484D)
    val Success = Color(0xFF2FA97B)
    val Surface = Color(0xFFF3F7FC)
    val Card = Color(0xEAFFFFFF)
    val Hairline = Color(0x99FFFFFF)

    val RadiusSm = 12.dp
    val RadiusMd = 18.dp
    val RadiusLg = 24.dp
    val RadiusXl = 28.dp
}

private val Scheme = lightColorScheme(
    primary = WeatherTokens.Accent,
    onPrimary = Color.White,
    secondary = WeatherTokens.TextSecondary,
    background = WeatherTokens.Surface,
    surface = Color.White,
    onSurface = WeatherTokens.TextPrimary,
    error = WeatherTokens.Danger,
)

/** 标准版基准字阶；大字版由 textSp 按档位换算，仍随系统字体缩放 */
@Composable
private fun appTypography() = Typography(
    displayLarge = TextStyle(fontSize = 80.textSp(), fontWeight = FontWeight.Light, lineHeight = 86.textSp()),
    headlineLarge = TextStyle(fontSize = 22.textSp(), fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 18.textSp(), fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 14.textSp(), fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 13.textSp(), fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontSize = 11.5.textSp(), fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.5.textSp(), fontWeight = FontWeight.Medium),
)

@Composable
fun QingJianWeatherTheme(largeText: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLargeText provides largeText) {
        MaterialTheme(colorScheme = Scheme, typography = appTypography(), content = content)
    }
}
