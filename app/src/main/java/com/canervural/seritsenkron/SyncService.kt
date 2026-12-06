package com.canervural.seritsenkron

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import kotlin.math.abs
import kotlin.math.max

/**
 * Ekrani kucuk bir sanal ekrana yansitir (64x36), kenar piksellerinin
 * ortalama rengini hesaplar ve OC21 seride gonderir.
 *
 * Servis bir kez baslayinca arka planda kalir:
 *  - TV ekrani kapaninca seridi sondurur, acilinca yakar.
 *  - Ekran yakalama dusmusse (TV bekleme modundan donunce) otomatik yeniden ister.
 */
class SyncService : Service() {

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "stop"
        private const val CHANNEL = "sync"

        // Ayarlar (Mac prototipiyle ayni mantik)
        private const val W = 64
        private const val H = 36
        private const val BORDER = 5          // kenardan kac piksel
        private const val FPS = 20
        private const val SMOOTH = 0.35f      // 0-1, kucuk = yumusak gecis
        private const val SAT_BOOST = 1.4f    // renk canliligi
        private const val MIN_DELTA = 4       // bu kadar degismediyse gonderme
        private const val BLACK_LEVEL = 12    // altinda serit soner

        @Volatile var status: String = "Durdu"
            private set
        /** Servis ayakta mi */
        @Volatile var running = false
            private set
        /** Ekran yakalama aktif mi */
        @Volatile var capturing = false
            private set

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, SyncService::class.java).setAction(ACTION_STOP))
        }
    }

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private var ble: BleLink? = null
    @Volatile private var screenOn = true

    private val cur = FloatArray(3)
    private val last = intArrayOf(-99, -99, -99)
    private val hsv = FloatArray(3)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("capture").also { it.start() }
        handler = Handler(thread.looper)
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenReceiver, f)
        running = true
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    ble?.write(Oc21.POWER_OFF)
                    setStatus("TV kapalı, şerit söndürüldü")
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    last[0] = -99   // ilk karede mutlaka renk gonder
                    ble?.write(Oc21.POWER_ON)
                    if (projection == null && Prefs.autoStart(c) && !Prefs.userStopped(c)) {
                        setStatus("Ekran yakalama yeniden isteniyor")
                        MainActivity.launchAuto(c)
                    } else {
                        setStatus("Çalışıyor")
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ble?.write(Oc21.POWER_OFF)
            stopSelf()
            return START_NOT_STICKY
        }

        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33)
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        else @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_DATA)
        val address = Prefs.address(this)
        if (data == null || address == null) {
            if (projection == null) stopSelf()
            return START_NOT_STICKY
        }

        startInForeground()
        if (ble == null) {
            ble = BleLink(this, address) { s -> setStatus(s) }.also { it.connect() }
        }
        handler.post { startProjection(code, data) }
        return START_NOT_STICKY
    }

    private fun startProjection(code: Int, data: Intent) {
        releaseProjection()
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val p = try { mpm.getMediaProjection(code, data) } catch (e: Exception) { null }
        if (p == null) { setStatus("Ekran yakalama başlatılamadı"); return }
        projection = p
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                handler.post {
                    if (projection !== p) return@post   // eski oturum, yenisini bozma
                    releaseProjection()
                    setStatus("Ekran yakalama durdu, TV açılınca yeniden başlayacak")
                }
            }
        }, handler)
        val r = ImageReader.newInstance(W, H, PixelFormat.RGBA_8888, 2)
        reader = r
        display = p.createVirtualDisplay(
            "serit-senkron", W, H, 160,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            r.surface, null, handler
        )
        capturing = true
        setStatus("Çalışıyor")
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun releaseProjection() {
        capturing = false
        handler.removeCallbacks(tick)
        try { display?.release() } catch (_: Exception) { }
        try { reader?.close() } catch (_: Exception) { }
        try { projection?.stop() } catch (_: Exception) { }
        display = null; reader = null; projection = null
    }

    private val tick = object : Runnable {
        override fun run() {
            val start = System.currentTimeMillis()
            try {
                val img = reader?.acquireLatestImage()
                if (img != null) {
                    if (screenOn) process(img)
                    img.close()
                }
            } catch (_: Exception) { }
            if (capturing) {
                val wait = (1000L / FPS) - (System.currentTimeMillis() - start)
                handler.postDelayed(this, max(1L, wait))
            }
        }
    }

    private fun process(img: android.media.Image) {
        val plane = img.planes[0]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pxStride = plane.pixelStride
        var sr = 0L; var sg = 0L; var sb = 0L; var n = 0
        for (y in 0 until H) {
            val edgeRow = y < BORDER || y >= H - BORDER
            var x = 0
            while (x < W) {
                if (!edgeRow && x == BORDER) { x = W - BORDER; continue }
                val i = y * rowStride + x * pxStride
                val pr = buf.get(i).toInt() and 0xFF
                val pg = buf.get(i + 1).toInt() and 0xFF
                val pb = buf.get(i + 2).toInt() and 0xFF
                x++
                // Korumali / HDR video katmani bos YUV olarak gelir = saf yesil.
                // SDR'de ~(0,135,0), HDR'de daha parlak (~0,255,0) olabiliyor.
                // Kirmizi ve mavisi neredeyse sifir, yesili belirgin pikselleri say.
                if (pr < 24 && pb < 24 && pg > 80) continue
                sr += pr; sg += pg; sb += pb
                n++
            }
        }
        // Kenarlarin cogu "bos video" ise bu kareyi atla, serit son rengi korur.
        val total = 2 * BORDER * W + 2 * BORDER * (H - 2 * BORDER)
        if (n < total / 4) return

        // Doygunluk ve parlaklik
        Color.RGBToHSV((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt(), hsv)
        hsv[1] = (hsv[1] * SAT_BOOST).coerceAtMost(1f)
        hsv[2] = (hsv[2] * Prefs.gain(this) / 100f).coerceAtMost(1f)
        val c = Color.HSVToColor(hsv)
        val target = floatArrayOf(Color.red(c).toFloat(), Color.green(c).toFloat(), Color.blue(c).toFloat())

        for (k in 0..2) cur[k] += (target[k] - cur[k]) * SMOOTH
        var r = cur[0].toInt().coerceIn(0, 255)
        var g = cur[1].toInt().coerceIn(0, 255)
        var b = cur[2].toInt().coerceIn(0, 255)
        if (maxOf(r, g, b) < BLACK_LEVEL) { r = 0; g = 0; b = 0 }

        val delta = maxOf(abs(r - last[0]), abs(g - last[1]), abs(b - last[2]))
        if (delta >= MIN_DELTA && ble?.write(Oc21.color(r, g, b)) == true) {
            last[0] = r; last[1] = g; last[2] = b
        }
    }

    private fun setStatus(s: String) {
        status = s
        try { getSystemService(NotificationManager::class.java).notify(1, buildNotification(s)) } catch (_: Exception) { }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Senkron", NotificationManager.IMPORTANCE_LOW)
        )
        val n = buildNotification("Başlatılıyor")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    override fun onDestroy() {
        running = false
        status = "Durdu"
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) { }
        releaseProjection()
        ble?.close()
        ble = null
        thread.quitSafely()
        super.onDestroy()
    }
}
