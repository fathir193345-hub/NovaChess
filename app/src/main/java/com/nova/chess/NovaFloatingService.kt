package com.nova.chess

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Choreographer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread
import kotlin.math.abs

class NovaFloatingService : Service() {

    companion object {
        @Volatile var showFps = true
        @Volatile var showNps = true
        @Volatile var showArrow = true
        @Volatile var depth = 12
    }

    private lateinit var wm: WindowManager
    private lateinit var fv: View
    private lateinit var logo: ImageView
    private lateinit var params: WindowManager.LayoutParams

    private var statsView: View? = null
    private var fpsText: TextView? = null
    private var npsText: TextView? = null
    private var depthText: TextView? = null

    private var menuView: View? = null
    private var playMenu: View? = null
    private var arrowView: ArrowOverlayView? = null

    @Volatile private var isAutoPlay = false
    private var playThread: Thread? = null
    private val ui = Handler(Looper.getMainLooper())

    private var skill = 20
    private var playColor = "w"

    private var iX = 0
    private var iY = 0
    private var iTX = 0f
    private var iTY = 0f
    private var drag = false

    private var frameCount = 0
    private var lastFpsTime = 0L
    private var fpsCallback: Choreographer.FrameCallback? = null

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        try {
            wm = getSystemService(WINDOW_SERVICE) as WindowManager
            addFloating()
            addArrow()
            addStatsOverlay()
            startFpsCounter()
            startStatsUpdater()
        } catch (t: Throwable) {
            Toast.makeText(this, "Err: ${t.message}", Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_STICKY
    }

    private fun addFloating() {
        fv = LayoutInflater.from(this).inflate(R.layout.floating_button, null)
        logo = fv.findViewById(R.id.novaLogo)
        val sp = (56 * resources.displayMetrics.density).toInt()
        params = WindowManager.LayoutParams(
            sp, sp,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 32; y = 400 }
        wm.addView(fv, params)

        val sl = 12
        logo.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    iX = params.x; iY = params.y
                    iTX = e.rawX; iTY = e.rawY; drag = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - iTX).toInt()
                    val dy = (e.rawY - iTY).toInt()
                    if (abs(dx) > sl || abs(dy) > sl) drag = true
                    if (drag) {
                        params.x = iX + dx
                        params.y = iY + dy
                        wm.updateViewLayout(fv, params)
                        updateStatsPosition()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> { if (!drag) v.performClick(); true }
                else -> false
            }
        }
        logo.setOnClickListener { toggleMainMenu() }
    }

    private fun addArrow() {
        try {
            val a = ArrowOverlayView(this)
            val p = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT)
            p.gravity = Gravity.TOP or Gravity.START
            wm.addView(a, p)
            arrowView = a
        } catch (_: Throwable) {}
    }

    private fun addStatsOverlay() {
        try {
            val sv = LayoutInflater.from(this).inflate(R.layout.fps_overlay, null)
            val sp = (56 * resources.displayMetrics.density).toInt()
            val p = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT)
            p.gravity = Gravity.TOP or Gravity.START
            p.x = params.x + sp + 8
            p.y = params.y
            wm.addView(sv, p)
            statsView = sv
            fpsText = sv.findViewById(R.id.fpsText)
            npsText = sv.findViewById(R.id.npsText)
            depthText = sv.findViewById(R.id.depthText)
            updateStatsVisibility()
        } catch (_: Throwable) {}
    }

    private fun updateStatsPosition() {
        statsView?.let {
            try {
                val sp = (56 * resources.displayMetrics.density).toInt()
                val p = it.layoutParams as WindowManager.LayoutParams
                p.x = params.x + sp + 8
                p.y = params.y
                wm.updateViewLayout(it, p)
            } catch (_: Throwable) {}
        }
    }

    private fun updateStatsVisibility() {
        fpsText?.visibility = if (showFps) View.VISIBLE else View.GONE
        npsText?.visibility = if (showNps) View.VISIBLE else View.GONE
        depthText?.visibility = if (showNps) View.VISIBLE else View.GONE
    }

    private fun startFpsCounter() {
        val ch = Choreographer.getInstance()
        lastFpsTime = System.currentTimeMillis()
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                frameCount++
                val now = System.currentTimeMillis()
                if (now - lastFpsTime >= 1000) {
                    fpsText?.text = "$frameCount fps"
                    frameCount = 0
                    lastFpsTime = now
                }
                if (showFps) ch.postFrameCallback(this)
            }
        }
        fpsCallback = cb
        ch.postFrameCallback(cb)
    }

    private fun startStatsUpdater() {
        ui.post(object : Runnable {
            override fun run() {
                try {
                    val nps = StockfishEngine.lastNps
                    val d = StockfishEngine.lastDepth
                    npsText?.text = if (nps > 0) "${nps / 1000} knps" else "— knps"
                    depthText?.text = "d=$d"
                } catch (_: Throwable) {}
                ui.postDelayed(this, 1000)
            }
        })
    }

    private fun toggleMainMenu() {
        if (menuView != null) { hideAll(); return }
        hideAll()
        try {
            val mv = LayoutInflater.from(this).inflate(R.layout.floating_menu, null)
            val sp = (56 * resources.displayMetrics.density).toInt()
            val mp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = params.x + sp + 8
                y = params.y
            }
            mv.findViewById<LinearLayout>(R.id.menuScan).setOnClickListener {
                hideAll(); doScanOnce()
            }
            mv.findViewById<LinearLayout>(R.id.menuPlay).apply {
                val label = findViewById<TextView>(R.id.menuPlayText)
                label?.text = if (isAutoPlay) "Auto Play · ON" else "Auto Play"
                setOnClickListener {
                    hideAll()
                    if (isAutoPlay) toggleAutoPlay() else showPlayMenu()
                }
            }
            mv.findViewById<LinearLayout>(R.id.menuClose).setOnClickListener {
                hideAll(); stopSelf()
            }
            wm.addView(mv, mp); menuView = mv
        } catch (t: Throwable) {
            Toast.makeText(this, "Menu: ${t.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showPlayMenu() {
        try {
            val mv = LayoutInflater.from(this).inflate(R.layout.autoplay_menu, null)
            val sp = (56 * resources.displayMetrics.density).toInt()
            val mp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = params.x + sp + 8
                y = params.y
            }
            mv.findViewById<LinearLayout>(R.id.lvlCupu).setOnClickListener { hideAll(); startAutoPlay(0, 4) }
            mv.findViewById<LinearLayout>(R.id.lvlPemula).setOnClickListener { hideAll(); startAutoPlay(5, 6) }
            mv.findViewById<LinearLayout>(R.id.lvlMenengah).setOnClickListener { hideAll(); startAutoPlay(10, 8) }
            mv.findViewById<LinearLayout>(R.id.lvlMahir).setOnClickListener { hideAll(); startAutoPlay(15, 12) }
            mv.findViewById<LinearLayout>(R.id.lvlPro).setOnClickListener { hideAll(); startAutoPlay(20, 16) }
            mv.findViewById<LinearLayout>(R.id.lvlBack).setOnClickListener { hideAll(); toggleMainMenu() }
            wm.addView(mv, mp); playMenu = mv
        } catch (t: Throwable) {
            Toast.makeText(this, "Play menu: ${t.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideAll() {
        menuView?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        menuView = null
        playMenu?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        playMenu = null
    }

    private fun applyResult(r: NovaAnalysisEngine.Result) {
        try {
            if (!showArrow || r.uci.length < 4) return
            val color = when {
                r.winProgress >= 65 -> "#3FB950"
                r.winProgress <= 35 -> "#F85149"
                else -> "#58A6FF"
            }
            arrowView?.setArrow(r.uci, r.bx, r.by, r.bw, r.bh, r.whiteBottom)
            arrowView?.setColor(color)
        } catch (_: Throwable) {}
    }

    private fun doScanOnce() {
        val f = NovaCaptureService.latestFrame
        if (f == null || NovaCaptureService.frameCount == 0) {
            Toast.makeText(this, "Layar belum tertangkap — tunggu 1-2 detik", Toast.LENGTH_SHORT).show()
            return
        }
        val age = System.currentTimeMillis() - NovaCaptureService.lastFrameTime
        if (age > 5000) {
            Toast.makeText(this, "Frame basi (${age / 1000}s), coba lagi", Toast.LENGTH_SHORT).show()
            return
        }
        thread {
            try {
                val r = NovaAnalysisEngine.analyze(f, skill, depth)
                ui.post {
                    if (r != null) applyResult(r)
                    else Toast.makeText(this, "Papan tidak terdeteksi", Toast.LENGTH_SHORT).show()
                }
            } catch (t: Throwable) {
                ui.post { Toast.makeText(this, "Err: ${t.message}", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    private fun startAutoPlay(sk: Int, dp: Int) {
        if (!NovaAccessibilityService.isReady()) {
            Toast.makeText(this,
                "Aktifkan NOVA di Settings > Accessibility dulu!", Toast.LENGTH_LONG).show()
            try {
                startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {}
            return
        }
        skill = sk
        depth = dp
        isAutoPlay = true
        Toast.makeText(this, "Auto Play ON (skill=$sk d=$dp)", Toast.LENGTH_LONG).show()
        playThread = thread { autoPlayLoop() }
    }

    private fun toggleAutoPlay() {
        isAutoPlay = false
        playThread?.interrupt()
        playThread = null
        Toast.makeText(this, "Auto Play OFF", Toast.LENGTH_SHORT).show()
    }

    private fun autoPlayLoop() {
        var lastFen = ""
        var lastMoveTime = 0L
        var consecErr = 0

        while (isAutoPlay) {
            try {
                val f = NovaCaptureService.latestFrame
                if (f == null) { Thread.sleep(500); continue }
                val age = System.currentTimeMillis() - NovaCaptureService.lastFrameTime
                if (age > 3000) { Thread.sleep(500); continue }

                val r = NovaAnalysisEngine.analyze(f, skill, depth)
                if (r == null) {
                    consecErr++
                    if (consecErr > 15) {
                        ui.post {
                            Toast.makeText(this, "Auto Play berhenti: papan tidak terdeteksi",
                                Toast.LENGTH_LONG).show()
                        }
                        break
                    }
                    Thread.sleep(1000)
                    continue
                }
                consecErr = 0
                ui.post { applyResult(r) }

                // Only play when our turn
                if (r.turn != playColor) { Thread.sleep(700); continue }

                // Skip if same position we already tried
                if (r.fen == lastFen) { Thread.sleep(800); continue }

                // Cooldown — don't spam
                val now = System.currentTimeMillis()
                if (now - lastMoveTime < 2500) { Thread.sleep(500); continue }

                val uci = r.uci
                if (uci.length < 4) { Thread.sleep(500); continue }

                val acc = NovaAccessibilityService.instance
                if (acc == null) { Thread.sleep(500); continue }

                val fromSq = uci.substring(0, 2)
                val toSq = uci.substring(2, 4)
                val cw = r.bw / 8f
                val ch = r.bh / 8f
                val fX = r.bx + (fromSq[0] - 'a' + 0.5f) * cw
                val fY = if (r.whiteBottom) r.by + (7 - (fromSq[1] - '1') + 0.5f) * ch
                         else r.by + ((fromSq[1] - '1') + 0.5f) * ch
                val tX = r.bx + (toSq[0] - 'a' + 0.5f) * cw
                val tY = if (r.whiteBottom) r.by + (7 - (toSq[1] - '1') + 0.5f) * ch
                         else r.by + ((toSq[1] - '1') + 0.5f) * ch

                // Do the drag
                acc.drag(fX, fY, tX, tY)
                lastFen = r.fen
                lastMoveTime = System.currentTimeMillis()

                // Wait long enough for UI to register
                Thread.sleep(2500)
            } catch (_: InterruptedException) {
                break
            } catch (_: Throwable) {
                try { Thread.sleep(500) } catch (_: Exception) { break }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isAutoPlay = false
        playThread?.interrupt()
        hideAll()
        fpsCallback?.let { try { Choreographer.getInstance().removeFrameCallback(it) } catch (_: Throwable) {} }
        try { if (::fv.isInitialized) wm.removeView(fv) } catch (_: Throwable) {}
        statsView?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        arrowView?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
