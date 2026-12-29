package com.example.pickupwidget.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.pickupwidget.PickupApp
import com.example.pickupwidget.R
import com.example.pickupwidget.data.PickupStoreProvider
import com.example.pickupwidget.databinding.ActivityMainBinding
import com.example.pickupwidget.databinding.DialogAddBinding
import com.example.pickupwidget.system.PickupIngest
import com.example.pickupwidget.widget.WidgetRefresher
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: PickupAdapter
    private val ioExecutor = Executors.newSingleThreadExecutor()

    /** onCreate 初始化成功后才允许 onResume 操作控件；崩溃兜底界面显示时保持 false */
    private var ready = false

    private val smsPermissions = arrayOf(
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.READ_SMS
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            super.onCreate(savedInstanceState)
        } catch (t: Throwable) {
            showCrash("super.onCreate", t, null)
            return
        }
        try {
            val saved = readAndClearSavedCrash()
            if (saved != null) {
                showCrash("上次运行崩溃", null, saved)
                return
            }
            setUp()
            ready = true
        } catch (t: Throwable) {
            showCrash("onCreate", t, null)
        }
    }

    private fun setUp() {
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applySystemBarInsets()

        adapter = PickupAdapter(
            onToggle = { item ->
                PickupStoreProvider.get(this)
                    .setPicked(item.id, !item.picked, System.currentTimeMillis())
                reloadAndRefreshWidget()
            },
            onDelete = { item ->
                PickupStoreProvider.get(this).delete(item.id)
                reloadAndRefreshWidget()
            }
        )
        binding.rvPickup.layoutManager = LinearLayoutManager(this)
        binding.rvPickup.adapter = adapter

        binding.btnSmsGrant.setOnClickListener {
            if (hasSmsPermission()) {
                openAppDetails()
            } else {
                ActivityCompat.requestPermissions(this, smsPermissions, REQ_SMS)
            }
        }

        binding.btnNotificationGrant.setOnClickListener {
            runCatching {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }.onFailure {
                Toast.makeText(this, "无法打开通知使用权设置", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnAdd.setOnClickListener { showAddDialog() }
        binding.btnRefresh.setOnClickListener {
            if (hasSmsPermission()) {
                scanInbox()
            } else {
                ActivityCompat.requestPermissions(this, smsPermissions, REQ_SMS)
            }
        }
    }

    /**
     * targetSdk 35 在 Android 15 上强制 edge-to-edge：statusBarColor 不再生效、内容会绘制到状态栏下方。
     * 这里按系统栏 + 挖孔的实际高度给根布局补内边距，避免标题与状态栏重叠。
     */
    private fun applySystemBarInsets() {
        val root = binding.root
        val baseLeft = root.paddingLeft
        val baseTop = root.paddingTop
        val baseRight = root.paddingRight
        val baseBottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(
                baseLeft + bars.left,
                baseTop + bars.top,
                baseRight + bars.right,
                baseBottom + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    override fun onResume() {
        super.onResume()
        if (!ready) return
        updatePermissionLabels()
        reloadList()
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (!ready) return
        if (requestCode == REQ_SMS && grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        ) {
            updatePermissionLabels()
            scanInbox()
        } else {
            Toast.makeText(this, "未授予短信权限，可使用手动添加", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hasSmsPermission(): Boolean = smsPermissions.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasNotificationPermission(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    private fun updatePermissionLabels() {
        val smsGranted = hasSmsPermission()
        stylePermissionChip(binding.btnSmsGrant, smsGranted)
        binding.btnSmsGrant.setText(
            if (smsGranted) R.string.status_sms_granted else R.string.status_sms_missing
        )
        val notificationGranted = hasNotificationPermission()
        stylePermissionChip(binding.btnNotificationGrant, notificationGranted)
        binding.btnNotificationGrant.setText(
            if (notificationGranted) R.string.status_notification_granted
            else R.string.status_notification_missing
        )
    }

    /** 已授权用浅绿胶囊，未授权用浅红胶囊，颜色全部来自静态资源 */
    private fun stylePermissionChip(view: TextView, granted: Boolean) {
        view.setBackgroundResource(
            if (granted) R.drawable.bg_pill_green else R.drawable.bg_pill_red
        )
        view.setTextColor(getColor(if (granted) R.color.green else R.color.red_deep))
    }

    private fun openAppDetails() {
        val uri = Uri.fromParts("package", packageName, null)
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
    }

    private fun showAddDialog() {
        val dialogBinding = DialogAddBinding.inflate(layoutInflater)
        AlertDialog.Builder(this)
            .setTitle(R.string.dialog_add_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val code = dialogBinding.etCode.text?.toString().orEmpty()
                if (code.isBlank()) {
                    Toast.makeText(this, "请输入取件码", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                PickupStoreProvider.get(this).addManual(
                    code = code,
                    station = dialogBinding.etStation.text?.toString().orEmpty(),
                    brand = dialogBinding.etBrand.text?.toString().orEmpty(),
                    now = System.currentTimeMillis()
                )
                reloadAndRefreshWidget()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    /** 首次授权后补扫最近 200 条收件箱短信，把历史取件码导入 */
    private fun scanInbox() {
        if (!hasSmsPermission()) return
        Toast.makeText(this, "正在扫描历史短信…", Toast.LENGTH_SHORT).show()
        ioExecutor.execute {
            var added = 0
            var scanned = 0
            runCatching {
                contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf("address", "body", "date"),
                    "type = ?",
                    arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString()),
                    "date DESC"
                )?.use { cursor ->
                    val addrIdx = cursor.getColumnIndex("address")
                    val bodyIdx = cursor.getColumnIndex("body")
                    val dateIdx = cursor.getColumnIndex("date")
                    while (cursor.moveToNext() && scanned < MAX_SCAN) {
                        scanned++
                        val sender = if (addrIdx >= 0) cursor.getString(addrIdx) else null
                        val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                        val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                        if (PickupIngest.ingest(applicationContext, sender, body, date, false)) {
                            added++
                        }
                    }
                }
            }.onFailure { it.printStackTrace() }
            runOnUiThread {
                if (!ready) return@runOnUiThread
                WidgetRefresher.refreshAll(applicationContext)
                reloadList()
                Toast.makeText(this, "扫描 $scanned 条，新增 $added 条取件码", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun reloadList() {
        val items = PickupStoreProvider.get(this).getAll()
        adapter.submitList(items)
        binding.tvEmpty.visibility = if (items.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun reloadAndRefreshWidget() {
        reloadList()
        WidgetRefresher.refreshAll(this)
    }

    // ---------- 崩溃取证界面：把堆栈直接显示在屏幕上并复制到剪贴板 ----------

    private fun readAndClearSavedCrash(): String? {
        val file = runCatching { PickupApp.crashFile(this) }.getOrNull() ?: return null
        if (!file.exists()) return null
        val text = runCatching { file.readText() }.getOrNull()
        runCatching { file.delete() }
        return text?.takeIf { it.isNotBlank() }
    }

    private fun showCrash(stage: String, error: Throwable?, savedText: String?) {
        ready = false
        val version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull()
        val report = buildString {
            append("启动失败：").append(stage).append("\n")
            append("机型：").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" / Android ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            append("版本：").append(version).append("\n")
            append("提示：全文已自动复制到剪贴板，可直接粘贴发送\n\n")
            append(savedText ?: error?.stackTraceToString().orEmpty())
        }
        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("pickup-crash", report))
        }

        val tv = TextView(this).apply {
            setTextIsSelectable(true)
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
            textSize = 11f
            setPadding(32, 48, 32, 32)
            this.text = report
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }
        container.addView(
            ScrollView(this).apply { addView(tv) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        if (savedText != null) {
            container.addView(Button(this).apply {
                text = "已看到，继续启动"
                setOnClickListener { recreate() }
            })
        }
        runCatching { window.setContentView(container) }
            .onFailure { Toast.makeText(this, "启动失败：$stage", Toast.LENGTH_LONG).show() }
    }

    companion object {
        private const val REQ_SMS = 1001
        private const val MAX_SCAN = 200
    }
}
