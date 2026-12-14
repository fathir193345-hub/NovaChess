package com.nova.chess

import android.content.Context
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

object PieceClassifier {

    private val templates = mutableMapOf<String, Mat>()
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val symbols = listOf(
            "wK","wQ","wR","wB","wN","wP",
            "bK","bQ","bR","bB","bN","bP"
        )
        for (s in symbols) {
            try {
                val bmp = android.graphics.BitmapFactory.decodeStream(
                    context.assets.open("pieces/$s.png")
                )
                val mat = Mat()
                Utils.bitmapToMat(bmp, mat)
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2GRAY)
                Imgproc.resize(mat, mat, Size(50.0, 50.0))
                templates[s] = mat
            } catch (_: Exception) {}
        }
        initialized = true
    }

    fun classify(cell: Mat): String? {
        if (templates.isEmpty()) return null

        val gray = Mat()
        Imgproc.cvtColor(cell, gray, Imgproc.COLOR_RGBA2GRAY)

        val mean = MatOfDouble()
        val std = MatOfDouble()
        Core.meanStdDev(gray, mean, std)
        if (std.toArray()[0] < 15.0) return null

        val resized = Mat()
        Imgproc.resize(gray, resized, Size(50.0, 50.0))

        var bestScore = -1.0
        var bestPiece: String? = null
        for ((name, tpl) in templates) {
            val result = Mat()
            Imgproc.matchTemplate(resized, tpl, result, Imgproc.TM_CCOEFF_NORMED)
            val score = Core.minMaxLoc(result).maxVal
            if (score > bestScore) {
                bestScore = score
                bestPiece = name
            }
        }
        return if (bestScore > 0.4) bestPiece else null
    }

    fun toFenNotation(name: String): String = when (name) {
        "wK" -> "K"; "wQ" -> "Q"; "wR" -> "R"
        "wB" -> "B"; "wN" -> "N"; "wP" -> "P"
        "bK" -> "k"; "bQ" -> "q"; "bR" -> "r"
        "bB" -> "b"; "bN" -> "n"; "bP" -> "p"
        else -> ""
    }
}