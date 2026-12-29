package com.example.pickupwidget.widget

import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.example.pickupwidget.data.PickupStoreProvider

/** 两种尺寸共用交互逻辑；标准 AppWidget，与主进程同进程，共享同一 SQLite 连接 */
abstract class BasePickupWidgetProvider(
    private val size: String,
    private val pageKey: String,
    private val slotCount: Int
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: android.appwidget.AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val page = PickupStoreProvider.get(context).getPage(pageKey)
        val views = WidgetRenderer.build(context, size, page)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WidgetActions.ACTION_TOGGLE -> {
                val itemId = intent.getLongExtra(WidgetActions.EXTRA_ITEM_ID, -1L)
                if (itemId > 0) {
                    val store = PickupStoreProvider.get(context)
                    val item = store.getAll().firstOrNull { it.id == itemId }
                    if (item != null) {
                        store.setPicked(item.id, !item.picked, System.currentTimeMillis())
                        WidgetRefresher.refreshAll(context)
                    }
                }
                return
            }

            WidgetActions.ACTION_PAGE -> {
                val delta = intent.getIntExtra(WidgetActions.EXTRA_PAGE_DELTA, 0)
                if (delta != 0) {
                    val store = PickupStoreProvider.get(context)
                    val items = store.getAll()
                    val totalPages = maxOf(1, (items.size + slotCount - 1) / slotCount)
                    val next = (store.getPage(pageKey) + delta).coerceIn(0, totalPages - 1)
                    store.setPage(pageKey, next)
                    WidgetRefresher.refreshAll(context)
                }
                return
            }
        }
        super.onReceive(context, intent)
    }
}
