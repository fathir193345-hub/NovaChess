package com.nova.chess

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc

object BoardDetector {
    data class Det(
        val fen: String,
        val x: Int, val y: Int, val w: Int, val h: Int,
        val whiteBottom: Boolean)

    fun detect(screen: Bitmap): Det? {
        try {
            val mat = Mat(); Utils.bitmapToMat(screen, mat)
            val gray = Mat(); Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.equalizeHist(gray, gray)

            val thresholds = listOf(
                Pair(30.0, 90.0),
                Pair(50.0, 150.0),
                Pair(20.0, 60.0)
            )
            val minArea = (screen.width * screen.height) * 0.04

            for ((lo, hi) in thresholds) {
                val edges = Mat(); Imgproc.Canny(gray, edges, lo, hi)
                Imgproc.dilate(edges, edges, Mat(), Point(-1.0, -1.0), 2)
                val contours = ArrayList<MatOfPoint>()
                Imgproc.findContours(edges, contours, Mat(),
                    Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

                val candidate = contours
                    .filter { Imgproc.contourArea(it) > minArea }
                    .filter { c ->
                        val r = Imgproc.boundingRect(c)
                        if (r.height == 0) return@filter false
                        val ratio = r.width.toFloat() / r.height.toFloat()
                        ratio in 0.7f..1.4f
                    }
                    .maxByOrNull { Imgproc.contourArea(it) }
                    ?: continue

                val rect = Imgproc.boundingRect(candidate)
                if (rect.width < 150 || rect.height < 150) continue

                val det = buildFen(mat, rect)
                if (det != null) return det
            }
            return null
        } catch (e: Exception) {
            android.util.Log.e("NOVA", "detect err: ${e.message}")
            return null
        }
    }

    private fun buildFen(mat: Mat, rect: Rect): Det? {
        try {
            val cW = rect.width / 8.0
            val cH = rect.height / 8.0
            val wb = isWhiteBottom(Mat(mat, rect))
            val fen = StringBuilder()
            for (r in 0 until 8) {
                var empty = 0
                for (c in 0 until 8) {
                    val cell = Mat(mat, Rect(
                        rect.x + (c * cW).toInt(),
                        rect.y + (r * cH).toInt(),
                        cW.toInt(), cH.toInt()))
                    val p = PieceClassifier.classify(cell)
                    val f = if (p != null) PieceClassifier.toFenNotation(p) else ""
                    if (f.isEmpty()) empty++
                    else {
                        if (empty > 0) { fen.append(empty); empty = 0 }
                        fen.append(f)
                    }
                }
                if (empty > 0) fen.append(empty)
                if (r < 7) fen.append("/")
            }
            return Det("$fen w - - 0 1", rect.x, rect.y,
                rect.width, rect.height, wb)
        } catch (_: Exception) { return null }
    }

    private fun isWhiteBottom(board: Mat): Boolean {
        try {
            val h = board.rows(); val w = board.cols()
            val bl = board.submat(h - h/8, h, 0, w/8)
            val g = Mat(); Imgproc.cvtColor(bl, g, Imgproc.COLOR_RGBA2GRAY)
            val m = MatOfDouble(); val s = MatOfDouble()
            Core.meanStdDev(g, m, s)
            return m.toArray()[0] < 120.0
        } catch (_: Exception) { return true }
    }
}
