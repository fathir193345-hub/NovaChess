package com.nova.chess

import android.graphics.Bitmap
import kotlin.math.exp

object NovaAnalysisEngine {

    data class Result(
        val bestMove: String,
        val winPercent: String,
        val winProgress: Int,
        val evalText: String,
        val turn: String,
        val fen: String
    )

    fun analyze(screen: Bitmap): Result? {
        return try {
            val fen = BoardDetector.detect(screen) ?: return null
            val best = StockfishEngine.getBestMove(fen, depth = 12) ?: return null
            val evalCp = StockfishEngine.lastEval
            val mate = StockfishEngine.lastMate
            val turn = fen.split(" ").getOrNull(1) ?: "w"
            val (winPercent, winProgress) = calculateWinPercent(evalCp, mate, turn)
            val evalText = when {
                mate != null -> if (mate > 0) "M$mate" else "M${-mate}"
                evalCp != null -> String.format("%+.1f", evalCp / 100.0)
                else -> "—"
            }
            Result(formatMove(best), winPercent, winProgress, evalText, turn, fen)
        } catch (e: Exception) { null }
    }

    private fun formatMove(uci: String): String {
        if (uci.length < 4) return uci
        val from = uci.substring(0, 2)
        val to = uci.substring(2, 4)
        return if (uci.length > 4) "$from$to=${uci[4]}" else "$from→$to"
    }

    private fun calculateWinPercent(cp: Int?, mate: Int?, turn: String): Pair<String, Int> {
        mate?.let {
            val winForSide = it > 0
            val isWhite = turn == "w"
            val winForWhite = if (isWhite) winForSide else !winForSide
            return if (winForWhite) Pair("100%", 100) else Pair("0%", 0)
        }
        val eval = cp ?: 0
        val winProb = 50.0 + 50.0 * (2.0 / (1.0 + exp(-0.00368208 * eval)) - 1.0)
        val percent = if (turn == "w") winProb else 100.0 - winProb
        return Pair(String.format("%.1f%%", percent), percent.toInt().coerceIn(0, 100))
    }
}
