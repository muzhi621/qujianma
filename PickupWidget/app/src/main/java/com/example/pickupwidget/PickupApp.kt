package com.example.pickupwidget

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 仅用于崩溃取证：未捕获异常时把机型/系统/版本号与堆栈写入应用外部私有目录，
 * 下次启动时由 MainActivity 读出并直接显示在屏幕上，便于用户截图反馈。
 * 不联网、不上传任何内容。
 */
class PickupApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            writeCrashFile(this, "未捕获异常", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        const val CRASH_FILE = "last_crash.txt"

        fun crashFile(context: Context): File =
            File(context.getExternalFilesDir(null) ?: context.filesDir, CRASH_FILE)

        fun writeCrashFile(context: Context, stage: String, throwable: Throwable) {
            runCatching {
                val version = context.packageManager
                    .getPackageInfo(context.packageName, 0).versionName
                crashFile(context).writeText(
                    buildString {
                        append("阶段：").append(stage).append('\n')
                        append("时间：")
                            .append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date()))
                            .append('\n')
                        append("机型：").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                            .append(" / Android ").append(Build.VERSION.RELEASE)
                            .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                        append("版本：").append(version).append("\n\n")
                        append(throwable.stackTraceToString())
                    }
                )
            }
        }
    }
}
