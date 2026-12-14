package com.nova.chess

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc

object BoardDetector {

    fun detect(screen: Bitmap): String? {
        val mat = Mat()
        Utils.bitmapToMat(screen, mat)

        val gray = Mat()
        Imgproc.cvtColor(mat, gray, Imgproc.COLOR_RGBA2GRAY)

        val edges = Mat()
        Imgproc.Canny(gray, edges, 50.0, 150.0)

        val contours = ArrayList<MatOfPoint>()
        Imgproc.findContours(edges, contours, Mat(),
            Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

        val board = contours
            .filter { Imgproc.contourArea(it) > 10000 }
            .maxByOrNull { c ->
                val r = Imgproc.boundingRect(c)
                val ratio = r.width.toFloat() / r.height.toFloat()
                Imgproc.contourArea(c) * if (ratio in 0.8f..1.2f) 2f else 0.1f
            } ?: return null

        val rect = Imgproc.boundingRect(board)
        val cellW = rect.width / 8.0
        val cellH = rect.height / 8.0
        val fen = StringBuilder()

        for (row in 0 until 8) {
            var empty = 0
            for (col in 0 until 8) {
                val cellMat = Mat(mat, Rect(
                    rect.x + (col * cellW).toInt(),
                    rect.y + (row * cellH).toInt(),
                    cellW.toInt(), cellH.toInt()
                ))
                val pieceName = PieceClassifier.classify(cellMat)
                val pieceFen = if (pieceName != null) PieceClassifier.toFenNotation(pieceName) else ""
                if (pieceFen.isEmpty()) {
                    empty++
                } else {
                    if (empty > 0) { fen.append(empty); empty = 0 }
                    fen.append(pieceFen)
                }
            }
            if (empty > 0) fen.append(empty)
            if (row < 7) fen.append("/")
        }
        return "$fen w - - 0 1"
    }
}