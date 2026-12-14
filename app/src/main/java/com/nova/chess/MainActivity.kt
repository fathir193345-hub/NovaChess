package com.nova.chess

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.opencv.android.OpenCVLoader

class MainActivity : AppCompatActivity() {

    private lateinit var pm: MediaProjectionManager
    private lateinit var statusOpencv: TextView
    private lateinit var statusStockfish: TextView
    private lateinit var statusPieces: TextView
    private lateinit var statusCapture: TextView
    private lateinit var textLog: TextView
    private lateinit var btnStart: Button
    private lateinit var depthLabels: List<Pair<LinearLayout, TextView>>

    private val ui = Handler(Looper.getMainLooper())
    private var opencvOk = false
    private var stockfishOk = false
    private var piecesOk = false
    private var selectedDepth = 12

    private val projLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        try {
            if (r.resultCode == Activity.RESULT_OK && r.data != null) {
                val svc = Intent(this, NovaCaptureService::class.java).apply {
                    putExtra("resultCode", r.resultCode)
                    putExtra("data", r.data)
                }
                ContextCompat.startForegroundService(this, svc)
                startService(Intent(this, NovaFloatingService::class.java))
                log("NOVA aktif — logo muncul di layar")
            } else {
                log("Izin capture ditolak")
            }
        } catch (t: Throwable) {
            log("Error: ${t.message}")
        }
    }

    private val notifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { requestCapture() }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        try {
            setContentView(R.layout.activity_main)
            initViews()
            setupListeners()
            startInit()
            startMonitor()
        } catch (t: Throwable) {
            val tv = TextView(this)
            tv.text = "Fatal: ${t.message}"
            tv.setTextColor(android.graphics.Color.WHITE)
            tv.setBackgroundColor(android.graphics.Color.BLACK)
            setContentView(tv)
        }
    }

    private fun initViews() {
        statusOpencv = findViewById(R.id.statusOpencv)
        statusStockfish = findViewById(R.id.statusStockfish)
        statusPieces = findViewById(R.id.statusPieces)
        statusCapture = findViewById(R.id.statusCapture)
        textLog = findViewById(R.id.textLog)
        btnStart = findViewById(R.id.btnStart)
        pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        depthLabels = listOf(
            findViewById<LinearLayout>(R.id.depthFast) to findViewById(R.id.depthFastText),
            findViewById<LinearLayout>(R.id.depthNormal) to findViewById(R.id.depthNormalText),
            findViewById<LinearLayout>(R.id.depthStrong) to findViewById(R.id.depthStrongText),
            findViewById<LinearLayout>(R.id.depthMax) to findViewById(R.id.depthMaxText)
        )

        val prefs = getSharedPreferences("nova_prefs", MODE_PRIVATE)
        selectedDepth = prefs.getInt("depth", 12)
        NovaFloatingService.depth = selectedDepth
        updateDepthUI()

        NovaFloatingService.showFps = prefs.getBoolean("fps", true)
        NovaFloatingService.showNps = prefs.getBoolean("nps", true)
        NovaFloatingService.showArrow = prefs.getBoolean("arrow", true)
    }

    private fun setupListeners() {
        btnStart.setOnClickListener { requestPermissions() }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            stopService(Intent(this, NovaFloatingService::class.java))
            stopService(Intent(this, NovaCaptureService::class.java))
            NovaCaptureService.latestFrame = null
            log("NOVA dimatikan")
        }

        findViewById<LinearLayout>(R.id.depthFast).setOnClickListener { setDepth(8) }
        findViewById<LinearLayout>(R.id.depthNormal).setOnClickListener { setDepth(12) }
        findViewById<LinearLayout>(R.id.depthStrong).setOnClickListener { setDepth(16) }
        findViewById<LinearLayout>(R.id.depthMax).setOnClickListener { setDepth(20) }
    }

    private fun setDepth(d: Int) {
        selectedDepth = d
        NovaFloatingService.depth = d
        getSharedPreferences("nova_prefs", MODE_PRIVATE).edit().putInt("depth", d).apply()
        updateDepthUI()
        log("Depth diubah ke d=$d")
    }

    private fun updateDepthUI() {
        val depths = listOf(8, 12, 16, 20)
        depthLabels.forEachIndexed { idx, (layout, text) ->
            val selected = depths[idx] == selectedDepth
            layout.setBackgroundResource(
                if (selected) R.drawable.depth_selected else R.drawable.depth_normal)
            text.setTextColor(
                if (selected) 0xFF58A6FF.toInt() else 0xFFC9D1D9.toInt())
        }
    }

    private fun startInit() {
        Thread {
            try {
                ui.post { statusOpencv.text = "loading" }
                opencvOk = try { OpenCVLoader.initLocal() } catch (_: Throwable) { false }
                ui.post {
                    statusOpencv.text = if (opencvOk) "OK" else "GAGAL"
                    statusOpencv.setTextColor(
                        if (opencvOk) 0xFF3FB950.toInt() else 0xFFF85149.toInt())
                    log("OpenCV: ${if (opencvOk) "loaded" else "gagal"}")
                }

                if (opencvOk) {
                    ui.post { statusPieces.text = "loading" }
                    piecesOk = try { PieceClassifier.init(applicationContext) } catch (_: Throwable) { false }
                    ui.post {
                        statusPieces.text = if (piecesOk) "OK" else "sebagian"
                        statusPieces.setTextColor(
                            if (piecesOk) 0xFF3FB950.toInt() else 0xFFF9A825.toInt())
                        log("Pieces: ${if (piecesOk) "OK" else "terbatas"}")
                    }
                } else {
                    ui.post { statusPieces.text = "skip" }
                }

                ui.post { statusStockfish.text = "loading" }
                stockfishOk = try { StockfishEngine.init(applicationContext) } catch (_: Throwable) { false }
                ui.post {
                    statusStockfish.text = if (stockfishOk) "OK" else "GAGAL"
                    statusStockfish.setTextColor(
                        if (stockfishOk) 0xFF3FB950.toInt() else 0xFFF85149.toInt())
                    log("Stockfish: ${if (stockfishOk) "OK" else (StockfishEngine.lastError ?: "gagal")}")
                    if (!stockfishOk) log("Detail: ${StockfishEngine.debugInfo()}")
                }
            } catch (t: Throwable) {
                ui.post { log("Init error: ${t.message}") }
            }
        }.start()
    }

    private fun startMonitor() {
        Thread {
            while (true) {
                try {
                    val fc = NovaCaptureService.frameCount
                    val age = if (NovaCaptureService.lastFrameTime > 0)
                        (System.currentTimeMillis() - NovaCaptureService.lastFrameTime) / 1000
                    else -1
                    ui.post {
                        statusCapture.text = if (fc > 0)
                            "$fc frame · ${age}s lalu"
                        else "belum ada"
                        statusCapture.setTextColor(
                            if (fc > 0 && age in 0..2) 0xFF3FB950.toInt()
                            else if (fc > 0) 0xFFF9A825.toInt()
                            else 0xFF8B949E.toInt())
                    }
                    Thread.sleep(1000)
                } catch (_: Throwable) { break }
            }
        }.start()
    }

    private fun requestPermissions() {
        try {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
                log("Izinkan overlay dulu, lalu tap MULAI NOVA lagi")
                return
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this,
                    android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) {
                notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                return
            }
            requestCapture()
        } catch (t: Throwable) {
            log("Perm: ${t.message}")
        }
    }

    private fun requestCapture() {
        try {
            projLauncher.launch(pm.createScreenCaptureIntent())
        } catch (t: Throwable) {
            log("Capture: ${t.message}")
        }
    }

    private fun log(msg: String) {
        val ts = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date())
        textLog.append("\n[$ts] $msg")
    }
}
