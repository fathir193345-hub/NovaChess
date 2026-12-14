package com.nova.chess

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc

object BoardDetector {
    data class Det(
        val fen: String, val x: Int, val y: Int, val w: Int, val h: Int,
        val whiteBottom: Boolean)

    fun detect(screen: Bitmap): Det? {
        try {
            val m = Mat(); Utils.bitmapToMat(screen, m)
            val g = Mat(); Imgproc.cvtColor(m, g, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.equalizeHist(g, g)
            Imgproc.GaussianBlur(g, g, Size(5.0, 5.0), 0.0)
            val e = Mat(); Imgproc.Canny(g, e, 40.0, 120.0)
            val cs = ArrayList<MatOfPoint>()
            Imgproc.findContours(e, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            val b = cs.filter { Imgproc.contourArea(it) > 20000 }
                .maxByOrNull { c ->
                    val r = Imgproc.boundingRect(c)
                    val rt = r.width.toFloat() / r.height
                    Imgproc.contourArea(c) * if (rt in 0.85f..1.15f) 2f else 0.1f
                } ?: return null
            val rect = Imgproc.boundingRect(b)
            if (rect.width < 200 || rect.height < 200) return null
            val cW = rect.width / 8.0; val cH = rect.height / 8.0
            val wb = isWhiteBottom(Mat(m, rect))
            val fen = StringBuilder()
            for (r in 0 until 8) {
                var em = 0
                for (c in 0 until 8) {
                    val cell = Mat(m, Rect(
                        rect.x + (c*cW).toInt(), rect.y + (r*cH).toInt(),
                        cW.toInt(), cH.toInt()))
                    val p = PieceClassifier.classify(cell)
                    val f = if (p != null) PieceClassifier.toFen(p) else ""
                    if (f.isEmpty()) em++
                    else { if (em > 0) { fen.append(em); em = 0 }; fen.append(f) }
                }
                if (em > 0) fen.append(em)
                if (r < 7) fen.append("/")
            }
            return Det("$fen w - - 0 1", rect.x, rect.y, rect.width, rect.height, wb)
        } catch (_: Exception) { return null }
    }

    private fun isWhiteBottom(b: Mat): Boolean {
        try {
            val h = b.rows(); val w = b.cols()
            val bl = b.submat(h - h/8, h, 0, w/8)
            val g = Mat(); Imgproc.cvtColor(bl, g, Imgproc.COLOR_RGBA2GRAY)
            val m = MatOfDouble(); val s = MatOfDouble()
            Core.meanStdDev(g, m, s)
            return m.toArray()[0] < 120.0
        } catch (_: Exception) { return true }
    }
}
