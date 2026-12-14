package com.nova.chess

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.Switch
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
    private lateinit var statusRam: TextView
    private lateinit var textLog: TextView
    private lateinit var btnStart: Button
    private lateinit var switchFps: Switch
    private lateinit var switchNps: Switch
    private lateinit var switchArrow: Switch

    private val ui = Handler(Looper.getMainLooper())
    private var opencvOk = false
    private var stockfishOk = false
    private var piecesOk = false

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
                log("✅ NOVA aktif — logo muncul di layar")
            } else {
                log("❌ Izin capture ditolak")
            }
        } catch (t: Throwable) {
            log("❌ ${t.message}")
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
            startRamMonitor()
        } catch (t: Throwable) {
            // Fallback darurat
            val tv = TextView(this)
            tv.text = "Fatal: ${t.message}\n\n${t.stackTraceToString().take(800)}"
            tv.setTextColor(android.graphics.Color.WHITE)
            tv.setBackgroundColor(android.graphics.Color.BLACK)
            setContentView(tv)
        }
    }

    private fun initViews() {
        statusOpencv = findViewById(R.id.statusOpencv)
        statusStockfish = findViewById(R.id.statusStockfish)
        statusPieces = findViewById(R.id.statusPieces)
        statusRam = findViewById(R.id.statusRam)
        textLog = findViewById(R.id.textLog)
        btnStart = findViewById(R.id.btnStart)
        switchFps = findViewById(R.id.switchFps)
        switchNps = findViewById(R.id.switchNps)
        switchArrow = findViewById(R.id.switchArrow)
        pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    private fun setupListeners() {
        btnStart.setOnClickListener { requestPermissions() }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            stopService(Intent(this, NovaFloatingService::class.java))
            stopService(Intent(this, NovaCaptureService::class.java))
            NovaCaptureService.latestFrame = null
            log("⏹ NOVA dimatikan")
        }

        val prefs = getSharedPreferences("nova_prefs", MODE_PRIVATE)
        switchFps.isChecked = prefs.getBoolean("fps", true)
        switchNps.isChecked = prefs.getBoolean("nps", true)
        switchArrow.isChecked = prefs.getBoolean("arrow", true)

        fun save() {
            prefs.edit()
                .putBoolean("fps", switchFps.isChecked)
                .putBoolean("nps", switchNps.isChecked)
                .putBoolean("arrow", switchArrow.isChecked)
                .apply()
            NovaFloatingService.showFps = switchFps.isChecked
            NovaFloatingService.showNps = switchNps.isChecked
            NovaFloatingService.showArrow = switchArrow.isChecked
        }

        switchFps.setOnCheckedChangeListener { _, _ -> save() }
        switchNps.setOnCheckedChangeListener { _, _ -> save() }
        switchArrow.setOnCheckedChangeListener { _, _ -> save() }

        NovaFloatingService.showFps = switchFps.isChecked
        NovaFloatingService.showNps = switchNps.isChecked
        NovaFloatingService.showArrow = switchArrow.isChecked
    }

    private fun startInit() {
        Thread {
            try {
                ui.post { statusOpencv.text = "⏳ Loading..." }
                opencvOk = try { OpenCVLoader.initLocal() } catch (t: Throwable) {
                    log("OpenCV: ${t.message}"); false
                }
                ui.post {
                    statusOpencv.text = if (opencvOk) "✅ OK" else "❌ GAGAL"
                    statusOpencv.setTextColor(if (opencvOk) 0xFF3FB950.toInt() else 0xFFF85149.toInt())
                    log("OpenCV: ${if (opencvOk) "loaded" else "gagal load native lib"}")
                }

                if (opencvOk) {
                    ui.post { statusPieces.text = "⏳ Loading..." }
                    piecesOk = try { PieceClassifier.init(applicationContext) } catch (t: Throwable) { false }
                    ui.post {
                        statusPieces.text = if (piecesOk) "✅ ${PieceClassifier.let { "OK" }}" else "⚠ Terbatas"
                        statusPieces.setTextColor(if (piecesOk) 0xFF3FB950.toInt() else 0xFFF9A825.toInt())
                        log("Pieces: ${if (piecesOk) "OK" else "sebagian (${PieceClassifier.lastError ?: "unknown"})"}")
                    }
                } else {
                    ui.post {
                        statusPieces.text = "⚠ Skip"
                        statusPieces.setTextColor(0xFFF9A825.toInt())
                    }
                }

                ui.post { statusStockfish.text = "⏳ Loading..." }
                stockfishOk = try { StockfishEngine.init(applicationContext) } catch (t: Throwable) { false }
                ui.post {
                    statusStockfish.text = if (stockfishOk) "✅ OK" else "❌ GAGAL"
                    statusStockfish.setTextColor(if (stockfishOk) 0xFF3FB950.toInt() else 0xFFF85149.toInt())
                    log("Stockfish: ${if (stockfishOk) "OK" else (StockfishEngine.lastError ?: "gagal")}")
                    if (!stockfishOk) log("Detail: ${StockfishEngine.debugInfo()}")
                }

                ui.post {
                    if (opencvOk && stockfishOk) {
                        log("✅ Semua sistem siap. Tap MULAI NOVA.")
                        btnStart.isEnabled = true
                    } else {
                        log("⚠ Sebagian sistem gagal. Tetap bisa coba start.")
                        btnStart.isEnabled = true
                    }
                }
            } catch (t: Throwable) {
                ui.post { log("❌ Init error: ${t.message}") }
            }
        }.start()
    }

    private fun startRamMonitor() {
        Thread {
            while (true) {
                try {
                    val rt = Runtime.getRuntime()
                    val used = (rt.totalMemory() - rt.freeMemory()) / 1024 / 1024
                    val max = rt.maxMemory() / 1024 / 1024
                    ui.post { statusRam.text = "$used / $max MB" }
                    Thread.sleep(2000)
                } catch (_: Exception) { break }
            }
        }.start()
    }

    private fun requestPermissions() {
        try {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
                log("⚠ Izinkan overlay dulu, lalu tap MULAI NOVA lagi")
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
            log("❌ ${t.message}")
        }
    }

    private fun requestCapture() {
        try {
            projLauncher.launch(pm.createScreenCaptureIntent())
        } catch (t: Throwable) {
            log("❌ Capture: ${t.message}")
        }
    }

    private fun log(msg: String) {
        val ts = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        textLog.append("\n[$ts] $msg")
    }
}
