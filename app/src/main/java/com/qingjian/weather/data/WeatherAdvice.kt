package com.qingjian.weather.data

enum class AdviceTone { GOOD, WARN, DANGER, INFO }

data class AdviceChip(val title: String, val detail: String, val tone: AdviceTone)

data class WeatherAdvice(
    val headline: String,
    val summary: String,
    val chips: List<AdviceChip>,
)

/** 根据当前位置实况、预警、空气质量与未来 6 小时降水生成可执行的天气推荐 */
fun buildWeatherAdvice(snapshot: WeatherSnapshot): WeatherAdvice {
    val sk = snapshot.sk
    val temp = sk.temp.toFloatOrNull()
    val kind = WeatherCode.from(sk.weathercode)
    val aqi = sk.aqi.toIntOrNull()
    val alarm = snapshot.alarms.firstOrNull()
    val windLevel = Regex("(\\d+)").find(sk.WS)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val rainProb = snapshot.hourly.take(6).mapNotNull { it.jg.toIntOrNull() }.maxOrNull() ?: 0

    val cloth: String
    val feel: String
    when {
        temp == null -> {
            cloth = "留意气温变化"
            feel = "温度观测中"
        }
        temp <= -5f -> { cloth = "厚羽绒服 + 保暖内搭，护好口鼻"; feel = "体感严寒" }
        temp <= 5f -> { cloth = "厚外套或轻羽绒，早晚加围巾"; feel = "体感偏冷" }
        temp <= 15f -> { cloth = "夹克或薄毛衣，早晚注意添衣"; feel = "体感清凉" }
        temp <= 24f -> { cloth = "长袖或薄外套，昼夜温差留意"; feel = "体感舒适" }
        else -> { cloth = "轻薄透气衣物，午后注意防晒补水"; feel = "体感偏热" }
    }

    val chips = mutableListOf<AdviceChip>()
    chips += AdviceChip("穿衣", cloth, if (temp != null && temp <= 5f) AdviceTone.WARN else AdviceTone.INFO)

    when (kind) {
        WeatherKind.RAIN, WeatherKind.THUNDER -> chips += AdviceChip("雨具", "出门带伞，路面湿滑注意慢行", AdviceTone.WARN)
        WeatherKind.SNOW -> chips += AdviceChip("防滑", "穿防滑鞋，注意道路结冰", AdviceTone.WARN)
        WeatherKind.FOG -> chips += AdviceChip("出行", "能见度低，驾车减速并开雾灯", AdviceTone.WARN)
        else -> if (rainProb >= 40) {
            chips += AdviceChip("雨具", "未来 6 小时降水概率 $rainProb%，建议带伞", AdviceTone.WARN)
        } else {
            chips += AdviceChip("出行", "无降水打扰，适合通勤与短途出行", AdviceTone.GOOD)
        }
    }

    val aqiText = when {
        aqi == null -> "空气质量数据更新中"
        aqi <= 50 -> "空气优，适合户外慢跑与散步"
        aqi <= 100 -> "空气良，可正常安排户外活动"
        aqi <= 150 -> "轻度污染，敏感人群减少长时间户外"
        else -> "空气较差，建议佩戴口罩并减少户外运动"
    }
    chips += AdviceChip(
        "空气",
        aqiText,
        when {
            aqi == null -> AdviceTone.INFO
            aqi <= 100 -> AdviceTone.GOOD
            aqi <= 150 -> AdviceTone.WARN
            else -> AdviceTone.DANGER
        },
    )

    if (windLevel >= 5) chips += AdviceChip("防风", "${sk.WD} ${sk.WS}，高空坠物与骑行需注意", AdviceTone.WARN)

    val tempText = sk.temp.ifBlank { "--" }
    val weatherText = sk.weather.ifBlank { WeatherCode.label(sk.weathercode) }
    val aqiShort = when {
        aqi == null -> ""
        aqi <= 100 -> "，空气质量${aqiLevel(sk.aqi).first}，适合外出"
        else -> "，空气质量${aqiLevel(sk.aqi).first}，建议减少户外停留"
    }
    val headline = "当前 $tempText℃ $weatherText，$feel；$cloth"
    val summary = when {
        alarm != null -> "有「${alarm.w5}」气象预警生效，请优先关注安全提示。"
        rainProb >= 40 || kind == WeatherKind.RAIN || kind == WeatherKind.THUNDER -> "接下来 6 小时有降水可能，记得随身带伞。"
        else -> "未来 6 小时降水概率约 ${rainProb}%$aqiShort。"
    }
    // 生效中的气象预警优先级最高，永不被截断
    val finalChips = if (alarm != null) {
        listOf(AdviceChip("预警", alarm.w13.ifBlank { "${alarm.w5}预警" }, AdviceTone.DANGER)) + chips
    } else chips
    return WeatherAdvice(headline = headline, summary = summary, chips = finalChips.take(4))
}
