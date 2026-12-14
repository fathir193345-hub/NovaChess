package com.nova.chess

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class NovaAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: NovaAccessibilityService? = null
        fun isReady(): Boolean = instance != null
    }

    private val ui = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun tap(x: Float, y: Float, cb: (() -> Unit)? = null) {
        try {
            val p = Path().apply { moveTo(x, y) }
            val g = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(p, 0L, 60L))
                .build()
            dispatchGesture(g, object : GestureResultCallback() {
                override fun onCompleted(d: GestureDescription?) {
                    ui.postDelayed({ cb?.invoke() }, 200)
                }
                override fun onCancelled(d: GestureDescription?) {}
            }, null)
        } catch (_: Exception) { cb?.invoke() }
    }

    fun drag(fx: Float, fy: Float, tx: Float, ty: Float, cb: (() -> Unit)? = null) {
        try {
            val p = Path().apply { moveTo(fx, fy); lineTo(tx, ty) }
            val g = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(p, 0L, 250L))
                .build()
            dispatchGesture(g, object : GestureResultCallback() {
                override fun onCompleted(d: GestureDescription?) {
                    ui.postDelayed({ cb?.invoke() }, 200)
                }
                override fun onCancelled(d: GestureDescription?) {}
            }, null)
        } catch (_: Exception) { cb?.invoke() }
    }
}
