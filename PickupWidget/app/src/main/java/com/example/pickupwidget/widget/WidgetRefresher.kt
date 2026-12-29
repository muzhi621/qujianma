package com.example.pickupwidget.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.example.pickupwidget.data.PickupStoreProvider

/** 事件驱动主动刷新；不依赖 updatePeriodMillis 的 30 分钟最小周期 */
object WidgetRefresher {

    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        refresh(
            context,
            manager,
            PickupWidgetProvider::class.java,
            WidgetActions.SIZE_TIMELINE,
            PAGE_KEY_TIMELINE
        )
        refresh(
            context,
            manager,
            PickupWidgetSmallProvider::class.java,
            WidgetActions.SIZE_COMPACT,
            PAGE_KEY_COMPACT
        )
    }

    private fun refresh(
        context: Context,
        manager: AppWidgetManager,
        providerClass: Class<*>,
        size: String,
        pageKey: String
    ) {
        val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
        if (ids.isEmpty()) return
        val page = PickupStoreProvider.get(context).getPage(pageKey)
        val views = WidgetRenderer.build(context, size, page)
        for (id in ids) {
            manager.updateAppWidget(id, views)
        }
    }

    const val PAGE_KEY_TIMELINE = "page_timeline"
    const val PAGE_KEY_COMPACT = "page_compact"
}
