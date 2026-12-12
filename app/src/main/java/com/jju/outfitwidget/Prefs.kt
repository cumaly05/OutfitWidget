package com.jju.outfitwidget

import android.content.Context

/** 설정값과 마지막 날씨 응답(캐시)을 저장합니다. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("outfit_widget", Context.MODE_PRIVATE)

    var lat: Double
        get() = sp.getString("lat", null)?.toDoubleOrNull() ?: 37.5665
        set(v) = sp.edit().putString("lat", v.toString()).apply()
    var lon: Double
        get() = sp.getString("lon", null)?.toDoubleOrNull() ?: 126.9780
        set(v) = sp.edit().putString("lon", v.toString()).apply()
    var placeName: String
        get() = sp.getString("place", null) ?: "서울"
        set(v) = sp.edit().putString("place", v).apply()
    var useGps: Boolean
        get() = sp.getBoolean("use_gps", false)
        set(v) = sp.edit().putBoolean("use_gps", v).apply()

    var amHour: Int
        get() = sp.getInt("am_hour", 9)
        set(v) = sp.edit().putInt("am_hour", v).apply()
    var pmHour: Int
        get() = sp.getInt("pm_hour", 19)
        set(v) = sp.edit().putInt("pm_hour", v).apply()

    var darkTheme: Boolean
        get() = sp.getBoolean("dark", true)
        set(v) = sp.edit().putBoolean("dark", v).apply()
    /** 바깥 패널 불투명도 0~100 (카드는 항상 불투명) */
    var opacity: Int
        get() = sp.getInt("opacity", 70)
        set(v) = sp.edit().putInt("opacity", v).apply()

    var cacheJson: String?
        get() = sp.getString("cache", null)
        set(v) = sp.edit().putString("cache", v).apply()
    var cacheTime: Long
        get() = sp.getLong("cache_time", 0L)
        set(v) = sp.edit().putLong("cache_time", v).apply()
}
