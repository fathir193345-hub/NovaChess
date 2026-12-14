package com.nova.chess

import android.content.Context
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc

object PieceClassifier {
    private val templates = mutableMapOf<String, Mat>()
    private var initialized = false
    private const val TPL = 64

    @Volatile var ready = false
    @Volatile var lastError: String? = null

    fun init(context: Context): Boolean {
        if (initialized) return ready
        try {
            for (s in listOf("wK","wQ","wR","wB","wN","wP","bK","bQ","bR","bB","bN","bP")) {
                try {
                    val bmp = android.graphics.BitmapFactory.decodeStream(
                        context.assets.open("pieces/$s.png"))
                    if (bmp == null) continue
                    val m = Mat(); Utils.bitmapToMat(bmp, m)
                    Imgproc.cvtColor(m, m, Imgproc.COLOR_RGBA2GRAY)
                    Imgproc.resize(m, m, Size(TPL.toDouble(), TPL.toDouble()))
                    Imgproc.equalizeHist(m, m)
                    templates[s] = m
                } catch (t: Throwable) {
                    android.util.Log.w("NOVA", "piece $s failed: ${t.message}")
                }
            }
            initialized = true
            ready = templates.size >= 10
        } catch (t: Throwable) {
            lastError = t.message
            android.util.Log.e("NOVA", "PieceClassifier init err: ${t.message}")
        }
        return ready
    }

    private fun isLight(cell: Mat): Boolean {
        try {
            val h = cell.rows(); val w = cell.cols()
            val p = cell.submat(0, h / 4, 0, w / 4)
            val g = Mat(); Imgproc.cvtColor(p, g, Imgproc.COLOR_RGBA2GRAY)
            val m = MatOfDouble(); val s = MatOfDouble()
            Core.meanStdDev(g, m, s)
            return m.toArray()[0] > 120.0
        } catch (_: Throwable) { return true }
    }

    private fun ratio(cell: Mat, light: Boolean): Double {
        try {
            val g = Mat(); Imgproc.cvtColor(cell, g, Imgproc.COLOR_RGBA2GRAY)
            val h = Mat()
            Imgproc.calcHist(listOf(g), MatOfInt(0), Mat(), h,
                MatOfInt(256), MatOfFloat(0f, 256f))
            val t = cell.rows() * cell.cols().toDouble()
            var d = 0.0; var b = 0.0
            for (i in 0 until 256) {
                val v = h.get(i, 0)[0]
                if (i < 90) d += v
                if (i > 165) b += v
            }
            return if (light) d / t else b / t
        } catch (_: Throwable) { return 0.0 }
    }

    fun classify(cell: Mat): String? {
        if (templates.isEmpty() || cell.empty()) return null
        try {
            val light = isLight(cell)
            val r = ratio(cell, light)
            if (r < 0.06) return null
            val g = Mat(); Imgproc.cvtColor(cell, g, Imgproc.COLOR_RGBA2GRAY)
            val rs = Mat(); Imgproc.resize(g, rs, Size(TPL.toDouble(), TPL.toDouble()))
            Imgproc.equalizeHist(rs, rs)
            var best = -1.0; var name: String? = null
            for ((k, tpl) in templates) {
                val res = Mat()
                Imgproc.matchTemplate(rs, tpl, res, Imgproc.TM_CCOEFF_NORMED)
                val sc = Core.minMaxLoc(res).maxVal
                val isW = k.startsWith("w")
                val bonus = if ((light && !isW) || (!light && isW)) 0.08 else 0.0
                if (sc + bonus > best) { best = sc + bonus; name = k }
            }
            val th = if (r > 0.15) 0.35 else 0.45
            return if (best > th) name else null
        } catch (_: Throwable) { return null }
    }

    fun toFenNotation(name: String): String = when (name) {
        "wK" -> "K"; "wQ" -> "Q"; "wR" -> "R"; "wB" -> "B"; "wN" -> "N"; "wP" -> "P"
        "bK" -> "k"; "bQ" -> "q"; "bR" -> "r"; "bB" -> "b"; "bN" -> "n"; "bP" -> "p"
        else -> ""
    }
}
