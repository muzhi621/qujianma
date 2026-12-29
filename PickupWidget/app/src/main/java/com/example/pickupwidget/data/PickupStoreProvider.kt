package com.example.pickupwidget.data

import android.content.Context

/** 进程内单例 SQLiteOpenHelper，避免每次广播都新建连接 */
object PickupStoreProvider {
    @Volatile
    private var instance: PickupStore? = null

    fun get(context: Context): PickupStore {
        return instance ?: synchronized(this) {
            instance ?: PickupStore(context.applicationContext).also { instance = it }
        }
    }
}
