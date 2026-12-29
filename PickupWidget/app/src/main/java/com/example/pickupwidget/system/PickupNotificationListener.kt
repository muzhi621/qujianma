package com.example.pickupwidget.system

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * 通知监听通道：覆盖淘宝/京东/拼多多/菜鸟的到站通知。
 * 仅在用户于系统「通知使用权」中开启后才会回调。
 */
class PickupNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        runCatching {
            val extras = sbn.notification.extras ?: return
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
            val body = listOf(title, text, bigText)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" ")
            if (body.isBlank()) return
            PickupIngest.ingest(
                applicationContext,
                sbn.packageName,
                body,
                sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()
            )
        }.onFailure { Log.w(TAG, "处理通知失败", it) }
    }

    companion object {
        private const val TAG = "PickupNotificationListener"
    }
}
