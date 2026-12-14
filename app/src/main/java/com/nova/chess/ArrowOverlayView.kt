package com.nova.chess

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class ArrowOverlayView constructor(
    c: Context, a: AttributeSet? = null) : View(c, a) {

    private var fx = 0f; private var fy = 0f
    private var tx = 0f; private var ty = 0f
    private var vis = false
    private var colorHex = "#3FB950"

    private val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(colorHex)
        strokeWidth = 14f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(colorHex)
        style = Paint.Style.FILL
    }

    fun setArrow(uci: String, bx: Int, by: Int, bw: Int, bh: Int, wb: Boolean) {
        try {
            if (uci.length < 4) { vis = false; invalidate(); return }
            val f = px(uci.substring(0, 2), bx, by, bw, bh, wb)
            val t = px(uci.substring(2, 4), bx, by, bw, bh, wb)
            fx = f[0]; fy = f[1]; tx = t[0]; ty = t[1]
            vis = true; invalidate()
        } catch (_: Throwable) { vis = false }
    }

    fun setColor(hex: String) {
        try {
            colorHex = hex
            val c = Color.parseColor(hex)
            lp.color = c; hp.color = c; invalidate()
        } catch (_: Throwable) {}
    }

    fun clear() { vis = false; invalidate() }

    private fun px(sq: String, bx: Int, by: Int, bw: Int, bh: Int, wb: Boolean): FloatArray {
        val f = sq[0] - 'a'
        val r = sq[1] - '1'
        val cx = bx + (f + 0.5f) * (bw / 8f)
        val cy = if (wb) by + (7 - r + 0.5f) * (bh / 8f)
                 else by + (r + 0.5f) * (bh / 8f)
        return floatArrayOf(cx, cy)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!vis) return
        try {
            canvas.drawLine(fx, fy, tx, ty, lp)
            val a = atan2(ty - fy, tx - fx)
            val hl = 50f
            val hw = (34.0 * Math.PI / 180.0).toFloat()
            val p = Path()
            p.moveTo(tx, ty)
            p.lineTo(tx - hl * cos(a - hw), ty - hl * sin(a - hw))
            p.lineTo(tx - hl * cos(a + hw), ty - hl * sin(a + hw))
            p.close()
            canvas.drawPath(p, hp)
        } catch (_: Throwable) {}
    }
}
