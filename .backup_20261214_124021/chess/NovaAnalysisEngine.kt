package com.nova.chess

import android.graphics.Bitmap

object NovaAnalysisEngine {

    fun analyze(screen: Bitmap): String {
        return try {
            val fen = BoardDetector.detect(screen)
                ?: return "❌ Papan catur tidak terdeteksi.\nCoba arahkan layar ke papan."

            val best = StockfishEngine.getBestMove(fen, depth = 12)
                ?: return "❌ Engine tidak merespons"

            val eval = StockfishEngine.lastEval
            val evalStr = if (eval != null) String.format("%+.2f", eval / 100.0) else "?"
            val turn = if (fen.split(" ").getOrNull(1) == "w") "Putih" else "Hitam"

            "🎯 Giliran: $turn\n" +
            "➡️ Best move: ${best.uppercase()}\n" +
            "📊 Eval: $evalStr\n" +
            "🔍 FEN: ${fen.take(30)}…"
        } catch (e: Exception) {
            "⚠️ Error: ${e.message?.take(60)}"
        }
    }
}