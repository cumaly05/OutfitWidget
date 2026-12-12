package com.jju.outfitwidget

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

data class Item(val icon: Int, val label: String)
data class Tier(val all: String, val items: List<Item>)

/** 기온별 옷차림 표 (참고 이미지 기준) */
object Outfit {
    fun tierFor(t: Int): Tier = when {
        t >= 28 -> Tier(
            "민소매, 반팔, 반바지, 원피스",
            listOf(Item(R.drawable.ic_tank, "민소매"), Item(R.drawable.ic_shorts, "반바지"), Item(R.drawable.ic_dress, "원피스"))
        )
        t >= 23 -> Tier(
            "반팔, 얇은 셔츠, 반바지, 면바지",
            listOf(Item(R.drawable.ic_tee, "반팔"), Item(R.drawable.ic_sshirt, "얇은 셔츠"), Item(R.drawable.ic_chinos, "면바지"))
        )
        t >= 20 -> Tier(
            "얇은 가디건, 긴팔, 면바지, 청바지",
            listOf(Item(R.drawable.ic_cardigan, "얇은 가디건"), Item(R.drawable.ic_longtee, "긴팔"), Item(R.drawable.ic_jeans, "청바지"))
        )
        t >= 17 -> Tier(
            "얇은 니트, 맨투맨, 가디건, 청바지",
            listOf(Item(R.drawable.ic_knit, "얇은 니트"), Item(R.drawable.ic_mtm, "맨투맨"), Item(R.drawable.ic_jeans, "청바지"))
        )
        t >= 12 -> Tier(
            "자켓, 가디건, 야상, 스타킹, 청바지, 면바지",
            listOf(Item(R.drawable.ic_blazer, "자켓"), Item(R.drawable.ic_fieldjk, "야상"), Item(R.drawable.ic_chinos, "면바지"))
        )
        t >= 9 -> Tier(
            "자켓, 트렌치코트, 야상, 니트, 청바지, 스타킹",
            listOf(Item(R.drawable.ic_trench, "트렌치코트"), Item(R.drawable.ic_denimjk, "자켓"), Item(R.drawable.ic_knit, "니트"))
        )
        t >= 5 -> Tier(
            "코트, 가죽자켓, 히트텍, 니트, 레깅스",
            listOf(Item(R.drawable.ic_coat, "코트"), Item(R.drawable.ic_leather, "가죽자켓"), Item(R.drawable.ic_heattech, "히트텍"))
        )
        else -> Tier(
            "패딩, 두꺼운코트, 목도리, 기모제품",
            listOf(Item(R.drawable.ic_puffer, "패딩"), Item(R.drawable.ic_scarf, "목도리"), Item(R.drawable.ic_gloves, "장갑"))
        )
    }
}

enum class Precip { RAIN, SNOW }

data class Plan(
    val isTomorrow: Boolean,
    val amTemp: Double?,
    val pmTemp: Double?,
    val tier: Tier,
    val umbrella: Precip?,       // 출퇴근 시간대 비/눈 → 우산 아이콘
    val tomorrowAlert: Precip?,  // 내일 아침 출근길 비/눈 → 알림 줄
    val bigGap: Boolean          // 낮 동안 일교차 8도 이상
)

object Planner {
    private val SNOW_CODES = setOf(71, 73, 75, 77, 85, 86)
    private val RAIN_CODES = setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99)

    private fun precipAt(p: HourPoint, popThreshold: Int): Precip? {
        val snowy = p.code in SNOW_CODES || p.snow > 0.0
        val rainy = p.code in RAIN_CODES || p.precip >= 0.3 || p.pop >= popThreshold
        return when {
            snowy -> Precip.SNOW
            rainy -> Precip.RAIN
            else -> null
        }
    }

    private fun worst(list: List<Precip>): Precip? = when {
        Precip.SNOW in list -> Precip.SNOW
        Precip.RAIN in list -> Precip.RAIN
        else -> null
    }

    fun make(w: Weather, now: LocalDateTime, amHour: Int, pmHour: Int): Plan {
        val today = now.toLocalDate()
        // 퇴근 시간이 지나면(예: 20시부터) 내일 출퇴근 기준으로 바뀜
        val isTomorrow = now.hour > pmHour
        val day = if (isTomorrow) today.plusDays(1) else today

        fun at(d: LocalDate, h: Int): HourPoint? =
            w.hours.firstOrNull { it.time.toLocalDate() == d && it.time.hour == h }

        val am = at(day, amHour)
        val pm = at(day, pmHour)
        // 바깥에 있는 시간 중 더 추운 쪽에 맞춰 옷차림 추천
        val basis = listOfNotNull(am?.temp, pm?.temp).minOrNull() ?: w.currentTemp
        val tier = Outfit.tierFor(basis.roundToInt())

        // 출근(1시간 전~정각), 퇴근(정각~1시간 후) 시간대 강수
        val windows = listOf(amHour - 1, amHour, pmHour, pmHour + 1).mapNotNull { at(day, it) }
        val umbrella = worst(windows.mapNotNull { precipAt(it, 40) })

        // 내일 아침 출근길(2시간 전~정각)
        val tmr = today.plusDays(1)
        val tmrWindow = listOf(amHour - 2, amHour - 1, amHour).mapNotNull { at(tmr, it) }
        val alert = worst(tmrWindow.mapNotNull { precipAt(it, 50) })

        val dayTemps = w.hours.filter { it.time.toLocalDate() == day && it.time.hour in amHour..pmHour }.map { it.temp }
        val hi = dayTemps.maxOrNull()
        val lo = dayTemps.minOrNull()
        val bigGap = hi != null && lo != null && hi - lo >= 8.0

        return Plan(isTomorrow, am?.temp, pm?.temp, tier, umbrella, alert, bigGap)
    }
}
