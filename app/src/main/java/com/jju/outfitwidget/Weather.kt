package com.jju.outfitwidget

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime

data class HourPoint(
    val time: LocalDateTime,
    val temp: Double,
    val pop: Int,        // 강수확률 %
    val precip: Double,  // 강수량 mm
    val snow: Double,    // 적설 cm
    val code: Int        // WMO 날씨 코드
)

data class Weather(
    val currentTemp: Double,
    val currentCode: Int,
    val isDay: Boolean,
    val hours: List<HourPoint>
)

/** Open-Meteo (무료, API 키 불필요) */
object WeatherApi {

    fun fetchRaw(lat: Double, lon: Double): String {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,weather_code,is_day" +
                "&hourly=temperature_2m,precipitation_probability,precipitation,snowfall,weather_code" +
                "&timezone=auto&forecast_days=3"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 7000
        conn.readTimeout = 7000
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    fun parse(raw: String): Weather {
        val root = JSONObject(raw)
        val cur = root.getJSONObject("current")
        val h = root.getJSONObject("hourly")
        val times = h.getJSONArray("time")
        val temps = h.getJSONArray("temperature_2m")
        val pops = h.getJSONArray("precipitation_probability")
        val precs = h.getJSONArray("precipitation")
        val snows = h.getJSONArray("snowfall")
        val codes = h.getJSONArray("weather_code")
        val list = (0 until times.length()).map { i ->
            HourPoint(
                time = LocalDateTime.parse(times.getString(i)),
                temp = temps.optDouble(i, 0.0),
                pop = pops.optInt(i, 0),
                precip = precs.optDouble(i, 0.0),
                snow = snows.optDouble(i, 0.0),
                code = codes.optInt(i, 0)
            )
        }
        return Weather(
            currentTemp = cur.optDouble("temperature_2m", 0.0),
            currentCode = cur.optInt("weather_code", 0),
            isDay = cur.optInt("is_day", 1) == 1,
            hours = list
        )
    }
}

object Sky {
    fun desc(code: Int): String = when (code) {
        0 -> "맑음"
        1 -> "대체로 맑음"
        2 -> "구름 조금"
        3 -> "흐림"
        45, 48 -> "안개"
        in 51..57 -> "이슬비"
        in 61..67 -> "비"
        in 71..77 -> "눈"
        in 80..82 -> "소나기"
        85, 86 -> "눈"
        in 95..99 -> "뇌우"
        else -> "-"
    }

    fun icon(code: Int, isDay: Boolean): Int = when (code) {
        0, 1 -> if (isDay) R.drawable.ic_sky_sun else R.drawable.ic_sky_moon
        2 -> R.drawable.ic_sky_partly
        3 -> R.drawable.ic_sky_cloud
        45, 48 -> R.drawable.ic_sky_fog
        in 51..67, in 80..82 -> R.drawable.ic_sky_rain
        in 71..77, 85, 86 -> R.drawable.ic_sky_snow
        in 95..99 -> R.drawable.ic_sky_thunder
        else -> R.drawable.ic_sky_cloud
    }
}
