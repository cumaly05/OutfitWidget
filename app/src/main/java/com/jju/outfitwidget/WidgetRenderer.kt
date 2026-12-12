package com.jju.outfitwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

object WidgetRenderer {
    const val ACTION_REFRESH = "com.jju.outfitwidget.REFRESH"

    /** 네트워크로 날씨를 받아온 뒤 모든 위젯을 다시 그립니다. */
    fun refreshAsync(context: Context, pending: BroadcastReceiver.PendingResult?) {
        val app = context.applicationContext
        Thread {
            try {
                val p = Prefs(app)
                val ok = try {
                    val raw = WeatherApi.fetchRaw(p.lat, p.lon)
                    WeatherApi.parse(raw) // 형식 확인
                    p.cacheJson = raw
                    p.cacheTime = System.currentTimeMillis()
                    true
                } catch (e: Exception) {
                    false
                }
                renderAll(app, error = !ok)
            } finally {
                pending?.finish()
            }
        }.start()
    }

    fun renderAll(context: Context, error: Boolean = false) {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, OutfitWidgetProvider::class.java))
        for (id in ids) render(context, mgr, id, error)
    }

    fun render(context: Context, mgr: AppWidgetManager, id: Int, error: Boolean = false) {
        val p = Prefs(context)
        val weather = p.cacheJson?.let { runCatching { WeatherApi.parse(it) }.getOrNull() }

        val views: RemoteViews = if (Build.VERSION.SDK_INT >= 31) {
            // 안드로이드 12+: 위젯 크기에 맞춰 자동으로 레이아웃 전환
            RemoteViews(
                mapOf(
                    SizeF(180f, 100f) to build(context, true, p, weather, error),
                    SizeF(250f, 150f) to build(context, false, p, weather, error)
                )
            )
        } else {
            val opts = mgr.getAppWidgetOptions(id)
            val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            val compact = (w in 1 until 250) || (h in 1 until 150)
            build(context, compact, p, weather, error)
        }
        mgr.updateAppWidget(id, views)
    }

    private fun build(ctx: Context, compact: Boolean, p: Prefs, w: Weather?, error: Boolean): RemoteViews {
        val v = RemoteViews(ctx.packageName, if (compact) R.layout.widget_compact else R.layout.widget_main)
        val dark = p.darkTheme
        val main = if (dark) 0xFFF2F2F4.toInt() else 0xFF1C1C1E.toInt()
        val sub = if (dark) 0xFF9B9BA1.toInt() else 0xFF6C6C72.toInt()
        val chipBg = if (dark) R.drawable.bg_chip_dark else R.drawable.bg_chip_light

        // 반투명 바깥 패널 + 불투명 카드
        v.setImageViewResource(R.id.bg, if (dark) R.drawable.bg_panel_dark else R.drawable.bg_panel_light)
        v.setInt(R.id.bg, "setImageAlpha", (p.opacity.coerceIn(0, 100) * 255) / 100)
        v.setInt(R.id.card, "setBackgroundResource", if (dark) R.drawable.bg_card_dark else R.drawable.bg_card_light)
        v.setInt(R.id.chip_umbrella, "setBackgroundResource", chipBg)
        v.setInt(R.id.alert, "setBackgroundResource", chipBg)
        v.setInt(R.id.btn_settings, "setColorFilter", sub)

        val mainIds = mutableListOf(R.id.tv_temp, R.id.tv_alert, R.id.item1_label, R.id.item2_label, R.id.item3_label)
        val subIds = mutableListOf<Int>()
        if (compact) {
            subIds += R.id.tv_commute
        } else {
            mainIds += listOf(R.id.tv_place, R.id.tv_umbrella, R.id.tv_am, R.id.tv_pm)
            subIds += listOf(R.id.tv_updated, R.id.tv_day, R.id.tv_all)
        }
        mainIds.forEach { v.setTextColor(it, main) }
        subIds.forEach { v.setTextColor(it, sub) }

        v.setOnClickPendingIntent(R.id.root, refreshIntent(ctx))
        v.setOnClickPendingIntent(R.id.btn_settings, settingsIntent(ctx))

        if (w == null) {
            v.setTextViewText(R.id.tv_temp, "--°")
            val msg = if (error) "날씨를 불러오지 못했어요 · 탭해서 다시 시도" else "날씨 불러오는 중…"
            if (compact) v.setTextViewText(R.id.tv_commute, msg) else v.setTextViewText(R.id.tv_place, msg)
            v.setViewVisibility(R.id.chip_umbrella, View.GONE)
            v.setViewVisibility(R.id.alert, View.GONE)
            return v
        }

        val plan = Planner.make(w, LocalDateTime.now(), p.amHour, p.pmHour)
        fun t(d: Double?) = if (d == null) "--°" else "${d.roundToInt()}°"
        fun hh(h: Int) = String.format("%02d시", h)

        // 헤더
        v.setImageViewResource(R.id.iv_sky, Sky.icon(w.currentCode, w.isDay))
        v.setTextViewText(R.id.tv_temp, t(w.currentTemp))

        // 옷 아이콘 3개
        val iconIds = listOf(R.id.item1_icon, R.id.item2_icon, R.id.item3_icon)
        val labelIds = listOf(R.id.item1_label, R.id.item2_label, R.id.item3_label)
        plan.tier.items.forEachIndexed { i, item ->
            v.setImageViewResource(iconIds[i], item.icon)
            v.setTextViewText(labelIds[i], item.label)
        }

        // 우산 (추가옵션 1)
        v.setViewVisibility(R.id.chip_umbrella, if (plan.umbrella != null) View.VISIBLE else View.GONE)

        // 내일 아침 비/눈 (추가옵션 2)
        val alert = plan.tomorrowAlert
        v.setViewVisibility(R.id.alert, if (alert != null) View.VISIBLE else View.GONE)
        if (alert != null) {
            v.setImageViewResource(R.id.iv_alert, if (alert == Precip.SNOW) R.drawable.ic_sky_snow else R.drawable.ic_sky_rain)
        }

        if (compact) {
            v.setTextViewText(R.id.tv_commute, "출 ${t(plan.amTemp)} → 퇴 ${t(plan.pmTemp)}")
            if (alert != null) v.setTextViewText(R.id.tv_alert, if (alert == Precip.SNOW) "내일 눈" else "내일 비")
        } else {
            v.setTextViewText(R.id.tv_place, "${Sky.desc(w.currentCode)} · ${p.placeName}")
            val time = Instant.ofEpochMilli(p.cacheTime).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm"))
            v.setTextViewText(R.id.tv_updated, if (error) "$time 기준 · 연결 안 됨" else "$time 갱신")
            v.setTextViewText(
                R.id.tv_day,
                if (plan.bigGap) (if (plan.isTomorrow) "내일 · 일교차 큼" else "오늘 · 일교차 큼")
                else (if (plan.isTomorrow) "내일 출퇴근" else "오늘 출퇴근")
            )
            v.setTextViewText(R.id.tv_am, "출근 ${hh(p.amHour)}  ${t(plan.amTemp)}")
            v.setTextViewText(R.id.tv_pm, "퇴근 ${hh(p.pmHour)}  ${t(plan.pmTemp)}")
            v.setTextViewText(R.id.tv_all, plan.tier.all)
            v.setTextViewText(R.id.tv_umbrella, if (plan.umbrella == Precip.SNOW) "눈 · 우산" else "우산")
            if (alert != null) {
                v.setTextViewText(
                    R.id.tv_alert,
                    if (alert == Precip.SNOW) "내일 아침 출근길 눈 예보 · 조금 일찍 나서요"
                    else "내일 아침 출근길 비 예보 · 우산 챙겨요"
                )
            }
        }
        return v
    }

    private fun refreshIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, OutfitWidgetProvider::class.java).setAction(ACTION_REFRESH)
        return PendingIntent.getBroadcast(ctx, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun settingsIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(ctx, 2, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
