package com.example.pickupwidget.system

import android.content.Context
import com.example.pickupwidget.data.PickupStoreProvider
import com.example.pickupwidget.parser.PickupParser
import com.example.pickupwidget.widget.WidgetRefresher

/** 短信与通知两条通道的统一入库口：解析 → 去重 → 落库 → 主动刷新小部件 */
object PickupIngest {

    fun ingest(
        context: Context,
        sender: String?,
        body: String,
        receivedAt: Long,
        refreshWidget: Boolean = true
    ): Boolean {
        val parsed = PickupParser.parse(sender, body, receivedAt) ?: return false
        val inserted = PickupStoreProvider.get(context).insertOrUpdate(parsed)
        if (inserted && refreshWidget) {
            WidgetRefresher.refreshAll(context)
        }
        return inserted
    }
}
