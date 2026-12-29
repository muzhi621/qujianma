package com.example.pickupwidget.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.pickupwidget.R
import com.example.pickupwidget.data.PickupItem
import com.example.pickupwidget.data.PickupStoreProvider
import com.example.pickupwidget.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 构建深色时间线 RemoteViews；仅使用 XML 静态深色资源，满足小米深色模式适配要求 */
object WidgetRenderer {

    fun build(context: Context, size: String, page: Int): RemoteViews {
        val timeFormat = SimpleDateFormat("M/d HH:mm", Locale.CHINA)
        val isCompact = size == WidgetActions.SIZE_COMPACT
        val layoutRes = if (isCompact) R.layout.widget_compact else R.layout.widget_timeline
        val slotCount = if (isCompact) 3 else 4
        val views = RemoteViews(context.packageName, layoutRes)

        val items = PickupStoreProvider.get(context).getAll()
        val pendingCount = items.count { !it.picked }
        val totalPages = maxOf(1, (items.size + slotCount - 1) / slotCount)
        val safePage = page.coerceIn(0, totalPages - 1)

        views.setTextViewText(
            R.id.tvProgress,
            context.getString(R.string.widget_progress, pendingCount, items.size)
        )
        views.setTextViewText(
            R.id.tvPage,
            "${safePage + 1}/$totalPages"
        )

        // 点击标题/进度区打开主应用
        val openApp = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.tvProgress, openApp)
        views.setOnClickPendingIntent(R.id.tvTitle, openApp)

        val rowIds = intArrayOf(R.id.row0, R.id.row1, R.id.row2, R.id.row3)
        val statusIds = intArrayOf(R.id.ivStatus0, R.id.ivStatus1, R.id.ivStatus2, R.id.ivStatus3)
        val codeIds = intArrayOf(R.id.tvCode0, R.id.tvCode1, R.id.tvCode2, R.id.tvCode3)
        val metaIds = intArrayOf(R.id.tvMeta0, R.id.tvMeta1, R.id.tvMeta2, R.id.tvMeta3)

        val providerClass = if (isCompact) {
            PickupWidgetSmallProvider::class.java
        } else {
            PickupWidgetProvider::class.java
        }

        // 只遍历当前布局实际拥有的槽位：紧凑布局只有 row0..row2，
        // 对不存在的 id 调用 setViewVisibility 会让整次 RemoteViews 更新失败
        for (i in 0 until slotCount) {
            val index = safePage * slotCount + i
            val item = items.getOrNull(index)
            if (item == null) {
                views.setViewVisibility(rowIds[i], View.GONE)
                continue
            }
            views.setViewVisibility(rowIds[i], View.VISIBLE)
            views.setViewVisibility(statusIds[i], View.VISIBLE)
            views.setViewVisibility(codeIds[i], View.VISIBLE)
            views.setViewVisibility(metaIds[i], View.VISIBLE)

            views.setImageViewResource(
                statusIds[i],
                if (item.picked) R.drawable.ic_ring_picked else R.drawable.ic_ring_pending
            )
            // 已取行加浅灰圆角底，未取行透明；setBackgroundResource 是 RemoteViews 允许的反射方法
            views.setInt(
                rowIds[i],
                "setBackgroundResource",
                if (item.picked) R.drawable.bg_widget_row_picked else R.color.transparent
            )
            views.setTextViewText(codeIds[i], item.code)
            views.setTextColor(
                codeIds[i],
                context.getColor(
                    if (item.picked) R.color.text_picked else R.color.text_primary
                )
            )
            views.setTextViewText(
                metaIds[i],
                "${item.station} · ${timeFormat.format(Date(item.receivedAt))}"
            )
            views.setTextColor(
                metaIds[i],
                context.getColor(
                    if (item.picked) R.color.text_picked else R.color.text_secondary
                )
            )

            // requestCode 绑定 item.id，避免多条 PendingIntent 的 extras 互相覆盖
            val toggleIntent = Intent(context, providerClass).apply {
                action = WidgetActions.ACTION_TOGGLE
                putExtra(WidgetActions.EXTRA_ITEM_ID, item.id)
                putExtra(WidgetActions.EXTRA_SIZE, size)
            }
            views.setOnClickPendingIntent(
                rowIds[i],
                PendingIntent.getBroadcast(
                    context,
                    item.id.toInt() + 1000,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }

        val empty = items.isEmpty()
        views.setViewVisibility(R.id.tvEmpty, if (empty) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.tvProgress, if (empty) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.tvTitle, if (empty) View.GONE else View.VISIBLE)

        views.setOnClickPendingIntent(
            R.id.btnPrev,
            pageIntent(context, providerClass, size, -1, 2001)
        )
        views.setOnClickPendingIntent(
            R.id.btnNext,
            pageIntent(context, providerClass, size, 1, 2002)
        )
        return views
    }

    private fun pageIntent(
        context: Context,
        providerClass: Class<*>,
        size: String,
        delta: Int,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, providerClass).apply {
            action = WidgetActions.ACTION_PAGE
            putExtra(WidgetActions.EXTRA_PAGE_DELTA, delta)
            putExtra(WidgetActions.EXTRA_SIZE, size)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun formatTime(timestamp: Long): String =
        SimpleDateFormat("M/d HH:mm", Locale.CHINA).format(Date(timestamp))
}
