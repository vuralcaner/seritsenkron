package com.canervural.seritsenkron

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.app.AppOpsManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

/** Kumandayla kullanilacak sade ekran: seridi bul, baslat, durdur, ayarlar. */
@SuppressLint("MissingPermission")
class MainActivity : Activity() {

    companion object {
        private const val EXTRA_AUTO = "auto"

        /** TV acilisinda / ekran uyaninca: izni al, servisi baslat, ekrani kapat. */
        fun launchAuto(ctx: Context) {
            try {
                ctx.startActivity(
                    Intent(ctx, MainActivity::class.java)
                        .putExtra(EXTRA_AUTO, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            } catch (_: Exception) { }
        }
    }

    private val REQ_PERM = 1
    private val REQ_CAPTURE = 2

    private val main = Handler(Looper.getMainLooper())
    private lateinit var statusText: TextView
    private lateinit var deviceText: TextView
    private lateinit var gainText: TextView
    private lateinit var autoButton: Button
    private lateinit var permText: TextView
    private lateinit var adapter: ArrayAdapter<String>
    private val found = LinkedHashMap<String, Pair<String, Int>>()   // adres -> (isim, rssi)
    private var scanning = false
    private var autoMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = dp(28)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.rgb(18, 18, 24))
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 28f
            setTextColor(Color.WHITE)
        })
        deviceText = text(18f, Color.LTGRAY)
        statusText = text(18f, Color.rgb(120, 200, 255))
        root.addView(deviceText)
        root.addView(statusText)

        // Ana butonlar
        val row1 = row()
        val bScan = button("1. Şeridi bul") { startScan() }
        val bStart = button("2. Senkronu başlat") { Prefs.setUserStopped(this, false); startSync() }
        val bStop = button("Durdur") {
            Prefs.setUserStopped(this, true)
            SyncService.stop(this)
            main.postDelayed({ refresh() }, 300)
        }
        row1.addView(bScan); row1.addView(bStart); row1.addView(bStop)
        root.addView(row1)

        // Ayarlar
        val row2 = row()
        gainText = text(18f, Color.WHITE).apply { setPadding(0, 0, dp(16), 0) }
        row2.addView(gainText)
        row2.addView(button("Parlaklık −") { changeGain(-10) })
        row2.addView(button("Parlaklık +") { changeGain(+10) })
        autoButton = button("") {
            Prefs.setAutoStart(this, !Prefs.autoStart(this)); refresh()
        }
        row2.addView(autoButton)
        row2.addView(button("İzinler") { openPermissions() })
        root.addView(row2)
        permText = text(15f, Color.rgb(255, 200, 120))
        root.addView(permText)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        val list = ListView(this).apply {
            this.adapter = this@MainActivity.adapter
            setOnItemClickListener { _, _, pos, _ -> pick(pos) }
        }
        root.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(text(14f, Color.GRAY).apply {
            text = "Not: Telefondaki duoCo uygulaması açıkken şerit TV'ye bağlanamaz."
        })
        setContentView(root)
        bStart.requestFocus()

        handleAuto(intent)
        if (!autoMode) askPermissions()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAuto(intent)
    }

    private fun handleAuto(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_AUTO, false) != true) return
        autoMode = true
        if (SyncService.capturing || Prefs.address(this) == null || neededPermissions().isNotEmpty()) {
            finishAuto(); return
        }
        startSync()
    }

    private fun finishAuto() {
        autoMode = false
        moveTaskToBack(true)
        finish()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        main.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        main.removeCallbacks(ticker)
        stopScan()
    }

    private val ticker = object : Runnable {
        override fun run() { refresh(); main.postDelayed(this, 1000) }
    }

    private fun refresh() {
        val n = Prefs.name(this)
        val a = Prefs.address(this)
        deviceText.text = if (a == null) "Şerit seçilmedi" else "Şerit: $n ($a)"
        statusText.text = "Durum: " + if (SyncService.running) SyncService.status else "Durdu"
        gainText.text = "Parlaklık: %${Prefs.gain(this)}"
        autoButton.text = "Otomatik başlat: " + if (Prefs.autoStart(this)) "AÇIK" else "KAPALI"
        permText.text = "İzinler — Ekran yakalama: " + ok(hasProjectionOp()) +
            "   Arka plandan açılma: " + ok(hasOverlay()) +
            "   Bekleme modunda açık kalma: " + ok(ignoresBattery())
    }

    private fun ok(b: Boolean?) = when (b) { true -> "✓"; false -> "✗"; null -> "?" }

    // ---------- otomatik baslatma izinleri ----------
    private fun hasOverlay(): Boolean = Settings.canDrawOverlays(this)

    private fun ignoresBattery(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    /** PROJECT_MEDIA appop'u sadece adb ile acilabilir; burada sadece durumu okuyoruz. */
    private fun hasProjectionOp(): Boolean? = try {
        val ops = getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow("android:project_media", applicationInfo.uid, packageName)
        else @Suppress("DEPRECATION")
            ops.checkOpNoThrow("android:project_media", applicationInfo.uid, packageName)
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { null }

    private fun tryOpen(i: Intent): Boolean = try { startActivity(i); true } catch (_: Exception) { false }

    private fun openPermissions() {
        val pkg = Uri.parse("package:$packageName")
        if (!hasOverlay()) {
            if (!tryOpen(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)) &&
                !tryOpen(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))) {
                toast("Bu TV'de 'diğer uygulamaların üzerinde göster' ayarı yok, adb komutu gerekli")
            }
            return
        }
        if (!ignoresBattery()) {
            @SuppressLint("BatteryLife")
            val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)
            if (!tryOpen(i) && !tryOpen(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
                toast("Bu TV'de pil optimizasyonu ayarı yok, adb komutu gerekli")
            }
            return
        }
        if (hasProjectionOp() != true) {
            toast("Ekran yakalama izni sadece bir kere adb ile açılabiliyor (README). Yoksa her başlatmada onay penceresi çıkar.")
            return
        }
        toast("Tüm izinler tamam")
    }

    private fun changeGain(d: Int) {
        Prefs.setGain(this, Prefs.gain(this) + d)
        refresh()
    }

    // ---------- izinler ----------
    private fun neededPermissions(): Array<String> {
        val p = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            p += Manifest.permission.BLUETOOTH_SCAN
            p += Manifest.permission.BLUETOOTH_CONNECT
        } else {
            p += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
        return p.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()
    }

    private fun askPermissions(): Boolean {
        val need = neededPermissions()
        if (need.isEmpty()) return true
        requestPermissions(need, REQ_PERM)
        return false
    }

    // ---------- tarama ----------
    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val name = result.scanRecord?.deviceName ?: result.device.name ?: "(isimsiz)"
            found[result.device.address] = name to result.rssi
            val rows = found.entries.sortedByDescending { it.value.second }
                .map { "${it.value.first}   ${it.key}   ${it.value.second} dBm" }
            adapter.clear(); adapter.addAll(rows)
        }
    }

    private fun startScan() {
        if (!askPermissions()) return
        val scanner = (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager)
            .adapter?.bluetoothLeScanner
        if (scanner == null) { toast("Bluetooth kapalı"); return }
        if (SyncService.running) { toast("Önce senkronu durdur"); return }
        found.clear(); adapter.clear()
        scanner.startScan(scanCb)
        scanning = true
        statusText.text = "Durum: taranıyor (10 sn)... listeden şeridi seç"
        main.postDelayed({ stopScan() }, 10_000)
    }

    private fun stopScan() {
        if (!scanning) return
        scanning = false
        try {
            (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager)
                .adapter?.bluetoothLeScanner?.stopScan(scanCb)
        } catch (_: Exception) { }
    }

    private fun pick(pos: Int) {
        val e = found.entries.sortedByDescending { it.value.second }.getOrNull(pos) ?: return
        Prefs.save(this, e.key, e.value.first)
        stopScan()
        toast("Seçildi: ${e.value.first}")
        refresh()
    }

    // ---------- senkron ----------
    private fun startSync() {
        if (!autoMode && !askPermissions()) return
        if (Prefs.address(this) == null) { toast("Önce şeridi bul ve seç"); return }
        if (SyncService.capturing) { toast("Zaten çalışıyor"); return }
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE)
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_CAPTURE) return
        if (resultCode != RESULT_OK || data == null) {
            toast("Ekran yakalama izni verilmedi")
            if (autoMode) finishAuto()
            return
        }
        val i = Intent(this, SyncService::class.java)
            .putExtra(SyncService.EXTRA_CODE, resultCode)
            .putExtra(SyncService.EXTRA_DATA, data)
        startForegroundService(i)
        if (autoMode) {
            finishAuto()
        } else {
            toast("Senkron başladı, uygulamadan çıkabilirsin")
            main.postDelayed({ refresh() }, 500)
        }
    }

    // ---------- yardimcilar ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun text(size: Float, color: Int) = TextView(this).apply {
        textSize = size; setTextColor(color); setPadding(0, dp(6), 0, 0)
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 18f
        isFocusable = true
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(16) }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
