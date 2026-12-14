package com.nova.chess

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder

class NovaCaptureService : Service() {

    private lateinit var projection: MediaProjection
    private lateinit var imageReader: ImageReader
    private var handlerThread: HandlerThread? = null
    private var imageHandler: Handler? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(1, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(1, buildNotification())
            }
        } catch (t: Throwable) {
            android.util.Log.e("NOVA", "startForeground: ${t.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra("resultCode", 0) ?: 0
        if (resultCode == 0) {
            android.util.Log.e("NOVA", "resultCode invalid")
            stopSelf()
            return START_NOT_STICKY
        }
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) {
            android.util.Log.e("NOVA", "data null")
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = mgr.getMediaProjection(resultCode, data)

            val dm = resources.displayMetrics
            imageReader = ImageReader.newInstance(
                dm.widthPixels, dm.heightPixels,
                android.graphics.PixelFormat.RGBA_8888, 3)

            handlerThread = HandlerThread("nova-capture").also { it.start() }
            imageHandler = Handler(handlerThread!!.looper)

            imageReader.setOnImageAvailableListener({ reader ->
                var image: android.media.Image? = null
                try {
                    image = reader.acquireLatestImage()
                    if (image != null) handleImage(image)
                } catch (t: Throwable) {
                    android.util.Log.e("NOVA", "listener: ${t.message}")
                } finally {
                    try { image?.close() } catch (_: Throwable) {}
                }
            }, imageHandler)

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    android.util.Log.w("NOVA", "MediaProjection stopped by system")
                    stopSelf()
                }
            }, imageHandler)

            projection.createVirtualDisplay(
                "nova-capture",
                dm.widthPixels, dm.heightPixels, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface, null, imageHandler)

            android.util.Log.i("NOVA", "Capture started: ${dm.widthPixels}x${dm.heightPixels}")
        } catch (t: Throwable) {
            android.util.Log.e("NOVA", "Capture start: ${t.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun handleImage(image: android.media.Image) {
        try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width

            if (rowPadding > 0) {
                val bmpWidth = image.width + rowPadding / pixelStride
                val bmp = Bitmap.createBitmap(bmpWidth, image.height, Bitmap.Config.ARGB_8888)
                buffer.rewind()
                bmp.copyPixelsFromBuffer(buffer)
                val cropped = Bitmap.createBitmap(bmp, 0, 0, image.width, image.height)
                bmp.recycle()
                latestFrame = cropped
            } else {
                val bmp = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
                buffer.rewind()
                bmp.copyPixelsFromBuffer(buffer)
                latestFrame = bmp
            }

            lastFrameTime = System.currentTimeMillis()
            frameCount++

            if (frameCount == 1) {
                android.util.Log.i("NOVA",
                    "First frame: ${image.width}x${image.height} stride=$rowStride pad=$rowPadding")
            }
        } catch (t: Throwable) {
            android.util.Log.e("NOVA", "handleImage: ${t.message}")
        }
    }

    private fun buildNotification(): Notification {
        val channelId = "nova_channel"
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(
                channelId, "NOVA Capture",
                NotificationManager.IMPORTANCE_LOW)
            ch.setShowBadge(false)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        return Notification.Builder(this, channelId)
            .setContentTitle("NOVA aktif")
            .setContentText("Layar sedang dibaca")
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { imageReader.close() } catch (_: Throwable) {}
        try { projection.stop() } catch (_: Throwable) {}
        try { handlerThread?.quitSafely() } catch (_: Throwable) {}
        latestFrame = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile var latestFrame: Bitmap? = null
        @Volatile var lastFrameTime: Long = 0L
        @Volatile var frameCount: Int = 0
    }
}
