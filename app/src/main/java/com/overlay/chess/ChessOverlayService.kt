package com.overlay.chess

import android.app.*
import android.content.Intent
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import java.util.zip.GZIPInputStream

class ChessOverlayService : Service() {
    companion object { const val TAG = "ChessOverlay" }

    private var wm: WindowManager? = null
    private var overlay: OverlayView? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var engine: UciEngine? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var lastAnalysisTime = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand called")
        try {
            val resultCode = intent?.getIntExtra("resultCode", 0) ?: 0
            val data = intent?.getParcelableExtra<Intent>("data")
            if (data != null) startOverlay(resultCode, data)
        } catch (t: Throwable) {
            Log.e(TAG, "startOverlay failed", t)
        }
        return START_STICKY
    }

    private fun startOverlay(resultCode: Int, data: Intent) {
        Log.d(TAG, "startOverlay begin")

        val channel = NotificationChannel("ov", "Overlay", NotificationManager.IMPORTANCE_LOW)
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        val notif = NotificationCompat.Builder(this, "ov")
            .setContentTitle("Chess Overlay").setContentText("Running")
            .setSmallIcon(android.R.drawable.ic_menu_info_details).build()
        startForeground(1, notif)
        Log.d(TAG, "foreground started")

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        overlay = OverlayView(this).apply {
            layoutParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
        }
        try {
            wm?.addView(overlay, overlay?.layoutParams)
            Log.d(TAG, "overlay view added")
        } catch (t: Throwable) {
            Log.e(TAG, "addView failed", t)
            return
        }

        val sf = applicationContext.filesDir.resolve("stockfish")
        if (!sf.exists()) {
            Log.d(TAG, "extracting stockfish")
            GZIPInputStream(assets.open("stockfish.gz")).use { ins ->
                sf.outputStream().use { ins.copyTo(it) }
            }
            sf.setExecutable(true)
        }
        try {
            engine = UciEngine(ProcessBuilder(sf.absolutePath).start())
            engine?.setStrength(2400, 3)
            Log.d(TAG, "engine started")
        } catch (t: Throwable) {
            Log.e(TAG, "engine start failed", t)
        }

        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = mpm.getMediaProjection(resultCode, data)
        mediaProjection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { Log.d(TAG, "MediaProjection stopped") }
        }, null)

        val dm = resources.displayMetrics
        val w = dm.widthPixels; val h = dm.heightPixels

        imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2).also { reader ->
            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "chess_cap", w, h, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface, null, null
            )
            Log.d(TAG, "virtualDisplay created")
            reader.setOnImageAvailableListener({ ir ->
                val image = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                val now = System.currentTimeMillis()
                if (now - lastAnalysisTime < 500) { image.close(); return@setOnImageAvailableListener }
                lastAnalysisTime = now

                val plane = image.planes[0]
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                plane.buffer.rewind()
                bitmap.copyPixelsFromBuffer(plane.buffer)
                image.close()

                scope.launch { analyzeFrame(bitmap, dm.widthPixels, dm.heightPixels) }
            }, null)
        }
    }

    private suspend fun analyzeFrame(bitmap: Bitmap, sw: Int, sh: Int) {
        val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val results = engine?.analyze(fen, depth = 12, multiPv = 3) ?: return
        if (results.isEmpty()) return

        val boardSize = sw.toFloat()
        val bx = 0f
        val by = sh * 0.30f

        withContext(Dispatchers.Main) {
            overlay?.apply {
                boardX = bx; boardY = by; cellSize = boardSize / 8f
                moves = results.map { it.bestMove }.filter { it.isNotEmpty() }
                labels = results.map { r ->
                    if (r.mate != 0) "M${r.mate}" else "${BoardUtils.cpToWinPercent(r.scoreCp)}%"
                }
                invalidate()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel(); engine?.stop()
        virtualDisplay?.release(); imageReader?.close(); mediaProjection?.stop()
        wm?.removeView(overlay)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}

object BoardUtils {
    fun cpToWinPercent(cp: Int): Int = (100.0 / (1.0 + Math.exp(-0.00368208 * cp))).toInt()
}
