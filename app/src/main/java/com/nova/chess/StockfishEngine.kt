package com.nova.chess

import android.content.Context
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

object StockfishEngine {

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    @Volatile var lastEval: Int? = null
    @Volatile var lastMate: Int? = null

    fun init(context: Context) {
        val bin = File(context.filesDir, "stockfish")
        if (!bin.exists()) {
            context.assets.open("stockfish").use { input ->
                bin.outputStream().use { output -> input.copyTo(output) }
            }
            bin.setExecutable(true)
        }
        process = ProcessBuilder(bin.absolutePath).start()
        writer = BufferedWriter(OutputStreamWriter(process!!.outputStream))
        reader = BufferedReader(InputStreamReader(process!!.inputStream))
        send("uci"); send("isready")
    }

    fun getBestMove(fen: String, depth: Int = 12): String? {
        if (process == null) return null
        lastEval = null; lastMate = null
        send("position fen $fen"); send("go depth $depth")
        var line: String?
        while (reader!!.readLine().also { line = it } != null) {
            val l = line ?: continue
            if (l.startsWith("info depth") && l.contains(" score ")) {
                Regex("score mate (-?\\d+)").find(l)?.let { lastMate = it.groupValues[1].toIntOrNull() }
                Regex("score cp (-?\\d+)").find(l)?.let { lastEval = it.groupValues[1].toIntOrNull() }
            }
            if (l.startsWith("bestmove")) return l.split(" ").getOrNull(1)
        }
        return null
    }

    private fun send(cmd: String) {
        try { writer?.write("$cmd\n"); writer?.flush() } catch (_: Exception) {}
    }
}
