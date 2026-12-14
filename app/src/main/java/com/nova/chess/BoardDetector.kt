package com.nova.chess

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc

data class BoardDet(
    val fen: String,
    val x: Int, val y: Int, val w: Int, val h: Int,
    val whiteBottom: Boolean)

object BoardDetector {

    fun detect(screen: Bitmap): BoardDet? {
        try {
            val mat = Mat(); Utils.bitmapToMat(screen, mat)
            val gray = Mat(); Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.equalizeHist(gray, gray)

            val minArea = (screen.width * screen.height) * 0.03

            val thresholds = listOf(
                Pair(30.0, 90.0),
                Pair(50.0, 150.0),
                Pair(20.0, 60.0),
                Pair(80.0, 200.0)
            )

            for ((lo, hi) in thresholds) {
                val edges = Mat(); Imgproc.Canny(gray, edges, lo, hi)
                Imgproc.dilate(edges, edges, Mat(), Point(-1.0, -1.0), 2)
                Imgproc.morphologyEx(edges, edges, Imgproc.MORPH_CLOSE,
                    Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0)))

                val contours = ArrayList<MatOfPoint>()
                Imgproc.findContours(edges, contours, Mat(),
                    Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

                val sorted = contours
                    .filter { Imgproc.contourArea(it) > minArea }
                    .sortedByDescending { Imgproc.contourArea(it) }
                    .take(5)

                for (c in sorted) {
                    val rect = Imgproc.boundingRect(c)
                    if (rect.width < 150 || rect.height < 150) continue
                    if (rect.height == 0) continue
                    val ratio = rect.width.toFloat() / rect.height.toFloat()
                    if (ratio !in 0.6f..1.6f) continue

                    val det = buildFen(mat, rect)
                    if (det != null && isValidFen(det.fen)) return det
                }
            }
            return null
        } catch (t: Throwable) {
            android.util.Log.e("NOVA", "detect err: ${t.message}")
            return null
        }
    }

    private fun isValidFen(fen: String): Boolean {
        try {
            val parts = fen.split(" ")
            if (parts.size < 2) return false
            val rows = parts[0].split("/")
            if (rows.size != 8) return false
            var kings = 0
            for (r in rows) {
                if (r.isEmpty()) return false
                if (r.toLowerCase().contains("k")) kings++
            }
            return kings >= 2
        } catch (_: Throwable) { return false }
    }

    private fun buildFen(mat: Mat, rect: Rect): BoardDet? {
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
            return BoardDet("$fen w - - 0 1", rect.x, rect.y,
                rect.width, rect.height, wb)
        } catch (_: Throwable) { return null }
    }

    private fun isWhiteBottom(board: Mat): Boolean {
        try {
            val h = board.rows(); val w = board.cols()
            val bl = board.submat(h - h/8, h, 0, w/8)
            val g = Mat(); Imgproc.cvtColor(bl, g, Imgproc.COLOR_RGBA2GRAY)
            val m = MatOfDouble(); val s = MatOfDouble()
            Core.meanStdDev(g, m, s)
            return m.toArray()[0] < 120.0
        } catch (_: Throwable) { return true }
    }
}
