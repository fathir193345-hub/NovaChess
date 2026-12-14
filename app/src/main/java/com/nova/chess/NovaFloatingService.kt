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
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread
import kotlin.math.abs

class NovaFloatingService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var floatingView: View
    private lateinit var logo: ImageView
    private lateinit var params: WindowManager.LayoutParams

    private var menuView: View? = null
    private var resultView: View? = null

    @Volatile private var isAutoMode = false
    private var autoThread: Thread? = null
    private val uiHandler = Handler(Looper.getMainLooper())

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            wm = getSystemService(WINDOW_SERVICE) as WindowManager
            addFloatingButton()
        } catch (e: Exception) {
            Toast.makeText(this, "NOVA error: ${e.message}", Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_STICKY
    }

    private fun addFloatingButton() {
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_button, null)
        logo = floatingView.findViewById(R.id.novaLogo)
        val sizePx = (56 * resources.displayMetrics.density).toInt()

        params = WindowManager.LayoutParams(
            sizePx, sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 32; y = 400 }

        wm.addView(floatingView, params)

        val touchSlop = 12
        logo.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x; initialY = params.y
                    initialTouchX = event.rawX; initialTouchY = event.rawY
                    isDragging = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) isDragging = true
                    if (isDragging) {
                        params.x = initialX + dx; params.y = initialY + dy
                        wm.updateViewLayout(floatingView, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) v.performClick()
                    true
                }
                else -> false
            }
        }

        logo.setOnClickListener { if (menuView != null) hideMenu() else showMenu() }
    }

    private fun showMenu() {
        try {
            val mv = LayoutInflater.from(this).inflate(R.layout.floating_menu, null)
            val sizePx = (56 * resources.displayMetrics.density).toInt()
            val mp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.START; x = params.x + sizePx + 8; y = params.y }

            mv.findViewById<TextView>(R.id.menuScan).setOnClickListener { hideMenu(); triggerScan() }
            mv.findViewById<TextView>(R.id.menuAuto).apply {
                text = if (isAutoMode) "🤖  Auto OFF" else "🤖  Auto ON"
                setOnClickListener { hideMenu(); toggleAutoMode() }
            }
            mv.findViewById<TextView>(R.id.menuClose).setOnClickListener { hideMenu(); stopSelf() }

            wm.addView(mv, mp); menuView = mv
        } catch (e: Exception) {
            Toast.makeText(this, "Menu error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideMenu() {
        menuView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        menuView = null
    }

    private fun ensureResultView() {
        if (resultView != null) return
        val rv = LayoutInflater.from(this).inflate(R.layout.result_overlay, null)
        val rp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 100 }
        wm.addView(rv, rp); resultView = rv
    }

    private fun showLoading() {
        ensureResultView()
        resultView?.findViewById<TextView>(R.id.resultBestMove)?.text = "..."
        resultView?.findViewById<TextView>(R.id.resultPercent)?.text = "Analisis"
        resultView?.findViewById<TextView>(R.id.resultFen)?.text = ""
        resultView?.findViewById<ProgressBar>(R.id.resultProgress)?.progress = 0
    }

    private fun showResult(r: NovaAnalysisEngine.Result) {
        ensureResultView()
        val rv = resultView ?: return
        rv.findViewById<TextView>(R.id.resultTurn)?.text =
            if (r.turn == "w") "Putih" else "Hitam"
        rv.findViewById<TextView>(R.id.resultBestMove)?.text = r.bestMove
        rv.findViewById<TextView>(R.id.resultPercent)?.text = r.winPercent
        rv.findViewById<TextView>(R.id.resultEval)?.text = r.evalText
        rv.findViewById<TextView>(R.id.resultFen)?.text = r.fen.take(60)
        rv.findViewById<ProgressBar>(R.id.resultProgress)?.progress = r.winProgress
        val color = when {
            r.winProgress >= 65 -> "#2E7D32"
            r.winProgress <= 35 -> "#C62828"
            else -> "#F9A825"
        }
        rv.findViewById<TextView>(R.id.resultPercent)?.setTextColor(
            android.graphics.Color.parseColor(color))
    }

    private fun toggleAutoMode() {
        isAutoMode = !isAutoMode
        Toast.makeText(this,
            if (isAutoMode) "Auto mode ON" else "Auto mode OFF", Toast.LENGTH_SHORT).show()
        if (isAutoMode) {
            autoThread = thread {
                while (isAutoMode) {
                    triggerScan()
                    try { Thread.sleep(2500) } catch (_: InterruptedException) { break }
                }
            }
        } else {
            autoThread?.interrupt(); autoThread = null
        }
    }

    private fun triggerScan() {
        val frame = NovaCaptureService.latestFrame ?: run {
            Toast.makeText(this, "Layar belum tertangkap", Toast.LENGTH_SHORT).show()
            return
        }
        uiHandler.post { showLoading() }
        thread {
            val result = NovaAnalysisEngine.analyze(frame)
            uiHandler.post {
                if (result != null) showResult(result)
                else Toast.makeText(this, "Papan tidak terdeteksi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isAutoMode = false
        autoThread?.interrupt()
        hideMenu()
        try { if (::floatingView.isInitialized) wm.removeView(floatingView) } catch (_: Exception) {}
        resultView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        resultView = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
