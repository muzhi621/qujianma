package com.example.pickupwidget.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** 接收系统短信广播；使用 goAsync 放到后台线程处理，避免 10 秒 ANR */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val pendingResult = goAsync()
        IO_EXECUTOR.execute {
            try {
                val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                if (!messages.isNullOrEmpty()) {
                    val sender = messages.first().displayOriginatingAddress
                    val body = messages.joinToString("") { it.messageBody }
                    val receivedAt = messages.first().timestampMillis
                        .takeIf { it > 0 } ?: System.currentTimeMillis()
                    PickupIngest.ingest(context.applicationContext, sender, body, receivedAt)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "处理短信失败", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "PickupSmsReceiver"
        private val IO_EXECUTOR: ExecutorService = Executors.newSingleThreadExecutor()
    }
}
