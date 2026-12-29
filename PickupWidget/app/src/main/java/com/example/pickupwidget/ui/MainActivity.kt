package com.example.pickupwidget.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import androidx.recyclerview.widget.LinearLayoutManager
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

    private val smsPermissions = arrayOf(
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.READ_SMS
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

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

    override fun onResume() {
        super.onResume()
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
        binding.btnSmsGrant.setText(
            if (hasSmsPermission()) R.string.status_sms_granted else R.string.status_sms_missing
        )
        binding.btnNotificationGrant.setText(
            if (hasNotificationPermission()) R.string.status_notification_granted
            else R.string.status_notification_missing
        )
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

    companion object {
        private const val REQ_SMS = 1001
        private const val MAX_SCAN = 200
    }
}
