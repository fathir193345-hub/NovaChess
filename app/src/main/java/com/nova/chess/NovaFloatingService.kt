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
import kotlin.random.Random

class NovaFloatingService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var fv: View
    private lateinit var logo: ImageView
    private lateinit var params: WindowManager.LayoutParams

    private var menuView: View? = null
    private var playMenu: View? = null
    private var resultView: View? = null
    private var arrowView: ArrowOverlayView? = null

    @Volatile private var isAutoAnalyze = false
    @Volatile private var isAutoPlay = false
    private var analyzeThread: Thread? = null
    private var playThread: Thread? = null
    private val ui = Handler(Looper.getMainLooper())

    private var depth = 12
    private var skill = 20
    private var playColor = "w"

    private var iX = 0
    private var iY = 0
    private var iTX = 0f
    private var iTY = 0f
    private var drag = false

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        try {
            wm = getSystemService(WINDOW_SERVICE) as WindowManager
            addFloating()
            addArrow()
        } catch (e: Exception) {
            Toast.makeText(this, "Err: ${e.message}", Toast.LENGTH_LONG).show()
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
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 32
            y = 400
        }
        wm.addView(fv, params)
        val sl = 12
        logo.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    iX = params.x; iY = params.y
                    iTX = e.rawX; iTY = e.rawY; drag = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - iTX).toInt()
                    val dy = (e.rawY - iTY).toInt()
                    if (abs(dx) > sl || abs(dy) > sl) drag = true
                    if (drag) {
                        params.x = iX + dx
                        params.y = iY + dy
                        wm.updateViewLayout(fv, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!drag) v.performClick()
                    true
                }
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
                PixelFormat.TRANSLUCENT
            )
            p.gravity = Gravity.TOP or Gravity.START
            wm.addView(a, p)
            arrowView = a
        } catch (_: Exception) {}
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
            mv.findViewById<TextView>(R.id.menuScan).setOnClickListener {
                hideAll(); doScanOnce()
            }
            mv.findViewById<TextView>(R.id.menuAuto).apply {
                text = if (isAutoAnalyze) "🤖  Auto OFF" else "🤖  Auto Analisis"
                setOnClickListener { hideAll(); toggleAutoAnalyze() }
            }
            mv.findViewById<TextView>(R.id.menuPlay).apply {
                text = if (isAutoPlay) "🎮  Play OFF" else "🎮  Auto Play"
                setOnClickListener {
                    hideAll()
                    if (isAutoPlay) toggleAutoPlay() else showPlayMenu()
                }
            }
            mv.findViewById<TextView>(R.id.menuClose).setOnClickListener {
                hideAll(); stopSelf()
            }
            wm.addView(mv, mp)
            menuView = mv
        } catch (e: Exception) {
            Toast.makeText(this, "Menu: ${e.message}", Toast.LENGTH_SHORT).show()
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
            mv.findViewById<TextView>(R.id.lvlCupu).setOnClickListener {
                hideAll(); startAutoPlay(0, 4)
            }
            mv.findViewById<TextView>(R.id.lvlPemula).setOnClickListener {
                hideAll(); startAutoPlay(5, 6)
            }
            mv.findViewById<TextView>(R.id.lvlMenengah).setOnClickListener {
                hideAll(); startAutoPlay(10, 8)
            }
            mv.findViewById<TextView>(R.id.lvlMahir).setOnClickListener {
                hideAll(); startAutoPlay(15, 12)
            }
            mv.findViewById<TextView>(R.id.lvlPro).setOnClickListener {
                hideAll(); startAutoPlay(20, 16)
            }
            mv.findViewById<TextView>(R.id.lvlBack).setOnClickListener {
                hideAll(); toggleMainMenu()
            }
            wm.addView(mv, mp)
            playMenu = mv
        } catch (e: Exception) {
            Toast.makeText(this, "Play menu: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideAll() {
        menuView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        menuView = null
        playMenu?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        playMenu = null
    }

    private fun ensureResult() {
        if (resultView != null) return
        try {
            val rv = LayoutInflater.from(this).inflate(R.layout.result_overlay, null)
            val rp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 100
            }
            wm.addView(rv, rp)
            resultView = rv
        } catch (_: Exception) {}
    }

    private fun showLoading() {
        ensureResult()
        resultView?.findViewById<TextView>(R.id.resultBestMove)?.text = "..."
        resultView?.findViewById<TextView>(R.id.resultPercent)?.text = "Analisis"
        resultView?.findViewById<TextView>(R.id.resultFen)?.text = ""
        resultView?.findViewById<ProgressBar>(R.id.resultProgress)?.progress = 0
    }

    private fun showResult(r: NovaAnalysisEngine.Result) {
        ensureResult()
        val rv = resultView ?: return
        rv.findViewById<TextView>(R.id.resultTurn)?.text =
            if (r.turn == "w") "Putih" else "Hitam"
        rv.findViewById<TextView>(R.id.resultBestMove)?.text = r.bestMove
        rv.findViewById<TextView>(R.id.resultPercent)?.text = r.winPercent
        rv.findViewById<TextView>(R.id.resultEval)?.text = r.evalText
        rv.findViewById<TextView>(R.id.resultFen)?.text = r.fen.take(60)
        rv.findViewById<ProgressBar>(R.id.resultProgress)?.progress = r.winProgress
        val c = when {
            r.winProgress >= 65 -> "#2E7D32"
            r.winProgress <= 35 -> "#C62828"
            else -> "#F9A825"
        }
        rv.findViewById<TextView>(R.id.resultPercent)?.setTextColor(
            android.graphics.Color.parseColor(c))
        if (r.uci.length >= 4) {
            arrowView?.setArrow(r.uci, r.bx, r.by, r.bw, r.bh, r.whiteBottom)
            arrowView?.setColor(if (r.winProgress >= 50) "#66BB6A" else "#EF5350")
        }
    }

    private fun doScanOnce() {
        val f = NovaCaptureService.latestFrame ?: run {
            Toast.makeText(this, "Layar belum tertangkap", Toast.LENGTH_SHORT).show()
            return
        }
        ui.post { showLoading() }
        thread {
            val r = NovaAnalysisEngine.analyze(f, skill, depth)
            ui.post {
                if (r != null) showResult(r)
                else Toast.makeText(this, "Papan tidak terdeteksi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun toggleAutoAnalyze() {
        isAutoAnalyze = !isAutoAnalyze
        Toast.makeText(
            this,
            if (isAutoAnalyze) "Auto Analisis ON" else "Auto Analisis OFF",
            Toast.LENGTH_SHORT
        ).show()
        if (isAutoAnalyze) {
            analyzeThread = thread {
                while (isAutoAnalyze) {
                    doScanOnce()
                    try { Thread.sleep(2500) } catch (_: InterruptedException) { break }
                }
            }
        } else {
            analyzeThread?.interrupt()
            analyzeThread = null
        }
    }

    private fun startAutoPlay(sk: Int, dp: Int) {
        if (!NovaAccessibilityService.isReady()) {
            Toast.makeText(
                this,
                "Aktifkan NOVA di Settings > Accessibility dulu!",
                Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(
                    Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {}
            return
        }
        skill = sk
        depth = dp
        try {
            val f = NovaCaptureService.latestFrame
            if (f != null) {
                val d = BoardDetector.detect(f)
                if (d != null) {
                    playColor = d.fen.split(" ").getOrNull(1) ?: "w"
                }
            }
        } catch (_: Exception) {}
        isAutoPlay = true
        Toast.makeText(
            this,
            "Auto Play ON (skill=$sk depth=$dp warna=$playColor)",
            Toast.LENGTH_LONG
        ).show()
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
        while (isAutoPlay) {
            try {
                val f = NovaCaptureService.latestFrame
                if (f == null) { Thread.sleep(500); continue }
                val r = NovaAnalysisEngine.analyze(f, skill, depth) ?: run {
                    Thread.sleep(800); continue
                }
                ui.post { showResult(r) }
                if (r.turn != playColor) { Thread.sleep(500); continue }
                if (r.fen == lastFen) { Thread.sleep(500); continue }
                lastFen = r.fen
                val uci = r.uci
                if (uci.length < 4) { Thread.sleep(500); continue }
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
                val acc = NovaAccessibilityService.instance
                if (acc == null) { Thread.sleep(500); continue }
                acc.drag(fX, fY, tX, tY) {
                    try { Thread.sleep(Random.nextLong(1500L, 3000L)) } catch (_: Exception) {}
                }
                Thread.sleep(3000)
            } catch (_: InterruptedException) { break }
            catch (_: Exception) { try { Thread.sleep(500) } catch (_: Exception) { break } }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isAutoAnalyze = false
        isAutoPlay = false
        analyzeThread?.interrupt()
        playThread?.interrupt()
        hideAll()
        try { if (::fv.isInitialized) wm.removeView(fv) } catch (_: Exception) {}
        resultView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        resultView = null
        arrowView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        arrowView = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
