package com.example.pickupwidget.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.pickupwidget.parser.PickupParser

data class PickupItem(
    val id: Long,
    val code: String,
    val station: String,
    val brand: String,
    val receivedAt: Long,
    val picked: Boolean,
    val pickedAt: Long?,
    val fingerprint: String
)

/**
 * 本地取件码存储。主进程与 :widgetProvider 进程共享同一数据库文件，
 * 使用 WAL + busy_timeout 降低跨进程读写冲突。
 * 不保存原始短信正文。
 */
class PickupStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    init {
        // 官方入口开启 WAL；不要在 onConfigure 里调用 db.enableWriteAheadLogging()
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_ITEMS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_CODE TEXT NOT NULL,
                $COL_STATION TEXT NOT NULL,
                $COL_BRAND TEXT NOT NULL,
                $COL_RECEIVED_AT INTEGER NOT NULL,
                $COL_PICKED INTEGER NOT NULL DEFAULT 0,
                $COL_PICKED_AT INTEGER,
                $COL_FINGERPRINT TEXT NOT NULL UNIQUE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_WIDGET_STATE (
                $COL_KEY TEXT PRIMARY KEY,
                $COL_VALUE INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 为初始版本；后续迁移在此按版本逐步添加，不清空用户已核销数据。
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        // PRAGMA busy_timeout 会返回一行结果，必须用 rawQuery；
        // 用 execSQL 会抛 SQLiteException: Queries can be performed using SQLiteDatabase query or rawQuery methods only
        runCatching { db.rawQuery("PRAGMA busy_timeout=3000", null).use { it.moveToFirst() } }
    }

    /** 返回 true 表示新插入；false 表示同指纹已存在（去重） */
    @Synchronized
    fun insertOrUpdate(parsed: PickupParser.ParseResult): Boolean {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_CODE, parsed.code)
            put(COL_STATION, parsed.station)
            put(COL_BRAND, parsed.brand)
            put(COL_RECEIVED_AT, parsed.receivedAt)
            put(COL_FINGERPRINT, parsed.fingerprint)
        }
        val inserted = db.insertWithOnConflict(TABLE_ITEMS, null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
        if (!inserted && parsed.station != "未知驿站") {
            // 短信与通知双通道先后到达时，补全更完整的驿站信息，但不重置已核销状态
            db.execSQL(
                "UPDATE $TABLE_ITEMS SET $COL_STATION = ?, $COL_BRAND = ? " +
                    "WHERE $COL_FINGERPRINT = ? AND $COL_STATION = '未知驿站'",
                arrayOf(parsed.station, parsed.brand, parsed.fingerprint)
            )
        }
        return inserted
    }

    @Synchronized
    fun addManual(code: String, station: String, brand: String, now: Long): Long {
        val normalizedCode = code.trim().uppercase()
        val normalizedStation = station.trim().ifBlank { "手动添加" }
        val fingerprint = "$normalizedCode|${normalizedStation.replace(Regex("\\s+"), "")}"
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_CODE, normalizedCode)
            put(COL_STATION, normalizedStation)
            put(COL_BRAND, brand.trim().ifBlank { "手动添加" })
            put(COL_RECEIVED_AT, now)
            put(COL_FINGERPRINT, fingerprint)
        }
        return db.insertWithOnConflict(TABLE_ITEMS, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    @Synchronized
    fun getAll(): List<PickupItem> {
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT * FROM $TABLE_ITEMS ORDER BY $COL_PICKED ASC, $COL_RECEIVED_AT DESC, $COL_ID DESC",
            null
        )
        return cursor.use { c ->
            val result = mutableListOf<PickupItem>()
            val idIdx = c.getColumnIndexOrThrow(COL_ID)
            val codeIdx = c.getColumnIndexOrThrow(COL_CODE)
            val stationIdx = c.getColumnIndexOrThrow(COL_STATION)
            val brandIdx = c.getColumnIndexOrThrow(COL_BRAND)
            val receivedIdx = c.getColumnIndexOrThrow(COL_RECEIVED_AT)
            val pickedIdx = c.getColumnIndexOrThrow(COL_PICKED)
            val pickedAtIdx = c.getColumnIndexOrThrow(COL_PICKED_AT)
            val fpIdx = c.getColumnIndexOrThrow(COL_FINGERPRINT)
            while (c.moveToNext()) {
                val pickedAt = if (c.isNull(pickedAtIdx)) null else c.getLong(pickedAtIdx)
                result.add(
                    PickupItem(
                        id = c.getLong(idIdx),
                        code = c.getString(codeIdx),
                        station = c.getString(stationIdx),
                        brand = c.getString(brandIdx),
                        receivedAt = c.getLong(receivedIdx),
                        picked = c.getInt(pickedIdx) != 0,
                        pickedAt = pickedAt,
                        fingerprint = c.getString(fpIdx)
                    )
                )
            }
            result
        }
    }

    @Synchronized
    fun setPicked(id: Long, picked: Boolean, now: Long) {
        val cv = ContentValues().apply {
            put(COL_PICKED, if (picked) 1 else 0)
            if (picked) put(COL_PICKED_AT, now) else putNull(COL_PICKED_AT)
        }
        writableDatabase.update(TABLE_ITEMS, cv, "$COL_ID = ?", arrayOf(id.toString()))
    }

    @Synchronized
    fun delete(id: Long) {
        writableDatabase.delete(TABLE_ITEMS, "$COL_ID = ?", arrayOf(id.toString()))
    }

    @Synchronized
    fun getPage(key: String): Int {
        val cursor = readableDatabase.rawQuery(
            "SELECT $COL_VALUE FROM $TABLE_WIDGET_STATE WHERE $COL_KEY = ?",
            arrayOf(key)
        )
        return cursor.use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    @Synchronized
    fun setPage(key: String, value: Int) {
        val cv = ContentValues().apply {
            put(COL_KEY, key)
            put(COL_VALUE, value)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_WIDGET_STATE,
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    companion object {
        private const val DB_NAME = "pickup_items.db"
        private const val DB_VERSION = 1

        private const val TABLE_ITEMS = "pickup_items"
        private const val COL_ID = "_id"
        private const val COL_CODE = "code"
        private const val COL_STATION = "station"
        private const val COL_BRAND = "brand"
        private const val COL_RECEIVED_AT = "received_at"
        private const val COL_PICKED = "picked"
        private const val COL_PICKED_AT = "picked_at"
        private const val COL_FINGERPRINT = "fingerprint"

        private const val TABLE_WIDGET_STATE = "widget_state"
        // 避免使用 key/value 这类 SQL 关键字做列名，统一加 state_ 前缀
        private const val COL_KEY = "state_key"
        private const val COL_VALUE = "state_value"
    }
}
