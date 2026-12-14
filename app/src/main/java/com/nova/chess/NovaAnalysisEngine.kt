package com.nova.chess

import android.graphics.Bitmap
import kotlin.math.exp

object NovaAnalysisEngine {
    data class Result(
        val bestMove: String,
        val uci: String,
        val winPercent: String,
        val winProgress: Int,
        val evalText: String,
        val turn: String,
        val fen: String,
        val bx: Int, val by: Int, val bw: Int, val bh: Int,
        val whiteBottom: Boolean)

    fun analyze(screen: Bitmap, skill: Int = 20, depth: Int = 12): Result? {
        return try {
            val d = BoardDetector.detect(screen) ?: return null
            StockfishEngine.setSkill(skill)
            val best = StockfishEngine.getBestMove(d.fen, depth) ?: return null
            val cp = StockfishEngine.lastEval
            val mate = StockfishEngine.lastMate
            val turn = d.fen.split(" ").getOrNull(1) ?: "w"
            val (wp, wpr) = calcWin(cp, mate, turn)
            val et = when {
                mate != null -> if (mate > 0) "M$mate" else "M${-mate}"
                cp != null -> String.format("%+.1f", cp / 100.0)
                else -> "—"
            }
            Result(fmt(best), best, wp, wpr, et, turn, d.fen,
                d.x, d.y, d.w, d.h, d.whiteBottom)
        } catch (_: Exception) { null }
    }

    private fun fmt(u: String): String {
        if (u.length < 4) return u
        return "${u.substring(0, 2)}→${u.substring(2, 4)}" +
            if (u.length > 4) "=${u[4]}" else ""
    }

    private fun calcWin(cp: Int?, mate: Int?, turn: String): Pair<String, Int> {
        mate?.let {
            val wfs = it > 0
            val isW = turn == "w"
            val winW = if (isW) wfs else !wfs
            return if (winW) Pair("100%", 100) else Pair("0%", 0)
        }
        val e = cp ?: 0
        val wp = 50.0 + 50.0 * (2.0 / (1.0 + exp(-0.00368208 * e)) - 1.0)
        val p = if (turn == "w") wp else 100.0 - wp
        return Pair(String.format("%.1f%%", p), p.toInt().coerceIn(0, 100))
    }
}
