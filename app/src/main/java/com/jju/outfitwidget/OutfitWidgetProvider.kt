package com.jju.outfitwidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

class OutfitWidgetProvider : AppWidgetProvider() {

    // 30분마다 + 위젯을 처음 놓았을 때
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRenderer.renderAll(context)               // 저장된 날씨로 즉시 표시
        WidgetRenderer.refreshAsync(context, goAsync()) // 최신 날씨로 갱신
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetRenderer.ACTION_REFRESH) {
            WidgetRenderer.refreshAsync(context, goAsync())
        }
    }

    // 크기 조절 시 (안드로이드 11 이하에서 레이아웃 전환)
    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        WidgetRenderer.render(context, appWidgetManager, appWidgetId)
    }
}
