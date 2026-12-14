package com.nova.chess

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import kotlin.concurrent.thread

class NovaFloatingService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var floatingView: View
    private lateinit var resultView: View
    private lateinit var resultText: TextView
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var resultParams: WindowManager.LayoutParams

    @Volatile private var isAutoMode = false
    private var autoThread: Thread? = null
    private val uiHandler = Handler(Looper.getMainLooper())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        setupFloatingButton()
        setupResultOverlay()
        return START_STICKY
    }

    private fun setupFloatingButton() {
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_button, null)
        val logo = floatingView.findViewById<ImageView>(R.id.novaLogo)

        params = WindowManager.LayoutParams(
            140, 140,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100; y = 400
        }

        wm.addView(floatingView, params)

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var isDragging = false

        logo.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x; initY = params.y
                    touchX = event.rawX; touchY = event.rawY
                    isDragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) isDragging = true
                    params.x = initX + dx
                    params.y = initY + dy
                    wm.updateViewLayout(floatingView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) logo.performClick()
                    true
                }
                else -> false
            }
        }

        logo.setOnClickListener { triggerScan() }
        logo.setOnLongClickListener {
            toggleAutoMode()
            true
        }
    }

    private fun setupResultOverlay() {
        resultView = LayoutInflater.from(this).inflate(R.layout.result_overlay, null)
        resultText = resultView.findViewById(R.id.resultText)

        resultParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 200
        }
        wm.addView(resultView, resultParams)
        resultView.visibility = View.GONE
    }

    private fun toggleAutoMode() {
        isAutoMode = !isAutoMode
        if (isAutoMode) {
            resultView.visibility = View.VISIBLE
            resultText.text = getString(R.string.auto_mode_on)
            autoThread = thread {
                while (isAutoMode) {
                    triggerScan()
                    try { Thread.sleep(2000) } catch (_: InterruptedException) { break }
                }
            }
        } else {
            autoThread?.interrupt()
            autoThread = null
            resultText.text = getString(R.string.auto_mode_off)
            uiHandler.postDelayed({
                if (!isAutoMode) resultView.visibility = View.GONE
            }, 1500)
        }
    }

    private fun triggerScan() {
        val frame = NovaCaptureService.latestFrame ?: return
        resultView.visibility = View.VISIBLE
        resultText.text = getString(R.string.scanning)
        thread {
            val result = NovaAnalysisEngine.analyze(frame)
            uiHandler.post {
                resultView.visibility = View.VISIBLE
                resultText.text = result
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isAutoMode = false
        autoThread?.interrupt()
        autoThread = null
        if (::floatingView.isInitialized) try { wm.removeView(floatingView) } catch (_: Exception) {}
        if (::resultView.isInitialized) try { wm.removeView(resultView) } catch (_: Exception) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null
}