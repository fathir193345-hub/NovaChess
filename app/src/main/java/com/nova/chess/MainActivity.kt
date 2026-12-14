package com.nova.chess

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.opencv.android.OpenCVLoader

class MainActivity : AppCompatActivity() {

    private lateinit var projectionManager: MediaProjectionManager
    private lateinit var statusText: TextView

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val svc = Intent(this, NovaCaptureService::class.java).apply {
                putExtra("resultCode", result.resultCode)
                putExtra("data", result.data)
            }
            ContextCompat.startForegroundService(this, svc)
            startService(Intent(this, NovaFloatingService::class.java))
            statusText.text = getString(R.string.status_active)
        } else {
            statusText.text = getString(R.string.perm_capture_required)
        }
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { requestCapture() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initEngines()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 120, 60, 60)
        }

        val title = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 32f
            setTextColor(getColor(R.color.nova_text))
            setPadding(0, 0, 0, 8)
        }

        val subtitle = TextView(this).apply {
            text = "AI Chess Assistant"
            textSize = 14f
            setTextColor(getColor(R.color.nova_text_secondary))
            setPadding(0, 0, 0, 32)
        }

        statusText = TextView(this).apply {
            text = getString(R.string.status_ready)
            textSize = 14f
            setTextColor(getColor(R.color.nova_text))
            setPadding(0, 0, 0, 24)
        }

        val startBtn = Button(this).apply {
            text = getString(R.string.start_nova)
            setOnClickListener { requestPermissions() }
        }

        val stopBtn = Button(this).apply {
            text = getString(R.string.stop_nova)
            setOnClickListener {
                stopService(Intent(this@MainActivity, NovaFloatingService::class.java))
                stopService(Intent(this@MainActivity, NovaCaptureService::class.java))
                NovaCaptureService.latestFrame = null
                statusText.text = getString(R.string.status_stopped)
            }
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(statusText)
        layout.addView(startBtn)
        layout.addView(stopBtn)
        setContentView(layout)

        projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    private fun initEngines() {
        try { OpenCVLoader.initLocal() } catch (_: Throwable) {}
        try { StockfishEngine.init(applicationContext) } catch (_: Exception) {}
        try { PieceClassifier.init(applicationContext) } catch (_: Exception) {}
    }

    private fun requestPermissions() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            ))
            statusText.text = getString(R.string.perm_overlay_required)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        requestCapture()
    }

    private fun requestCapture() {
        projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }
}