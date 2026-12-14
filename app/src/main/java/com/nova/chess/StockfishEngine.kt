package com.nova.chess

import android.content.Context
import java.io.*

object StockfishEngine {
    private var p: Process? = null
    private var w: BufferedWriter? = null
    private var r: BufferedReader? = null
    private val lock = Any()

    @Volatile var lastEval: Int? = null
    @Volatile var lastMate: Int? = null
    @Volatile var lastNps: Int = 0
    @Volatile var lastDepth: Int = 0
    @Volatile var ready = false
    @Volatile var lastError: String? = null

    private var curSkill = -1

    fun init(c: Context): Boolean {
        try {
            val bin = File(c.filesDir, "stockfish")
            if (!bin.exists()) {
                try {
                    c.assets.open("stockfish").use { i ->
                        bin.outputStream().use { o -> i.copyTo(o) }
                    }
                    bin.setExecutable(true)
                } catch (t: Throwable) {
                    lastError = "Stockfish asset tidak ada: ${t.message}"
                    android.util.Log.e("NOVA", lastError!!)
                    return false
                }
            }
            p = ProcessBuilder(bin.absolutePath).start()
            w = BufferedWriter(OutputStreamWriter(p!!.outputStream))
            r = BufferedReader(InputStreamReader(p!!.inputStream))
            send("uci")
            send("setoption name Threads value 2")
            send("setoption name Hash value 16")
            send("isready")
            ready = true
            return true
        } catch (t: Throwable) {
            lastError = t.message
            android.util.Log.e("NOVA", "Stockfish init err: ${t.message}")
            p = null
            return false
        }
    }

    fun setSkill(level: Int) {
        if (curSkill == level) return
        try {
            val s = level.coerceIn(0, 20)
            send("setoption name Skill Level value $s")
            curSkill = s
        } catch (_: Throwable) {}
    }

    fun getBestMove(fen: String, depth: Int = 12): String? {
        synchronized(lock) {
            try {
                if (p == null) return null
                lastEval = null; lastMate = null; lastNps = 0; lastDepth = 0
                send("position fen $fen")
                send("go depth $depth")
                var line: String?
                while (r?.readLine().also { line = it } != null) {
                    val l = line ?: continue
                    if (l.startsWith("info depth")) {
                        Regex("depth (\\d+)").find(l)?.let { lastDepth = it.groupValues[1].toIntOrNull() ?: 0 }
                        Regex("nps (\\d+)").find(l)?.let { lastNps = it.groupValues[1].toIntOrNull() ?: 0 }
                        if (l.contains(" score ")) {
                            Regex("score mate (-?\\d+)").find(l)?.let { lastMate = it.groupValues[1].toIntOrNull() }
                            Regex("score cp (-?\\d+)").find(l)?.let { lastEval = it.groupValues[1].toIntOrNull() }
                        }
                    }
                    if (l.startsWith("bestmove")) {
                        return l.split(" ").getOrNull(1)
                    }
                }
            } catch (_: Throwable) {}
        }
        return null
    }

    private fun send(cmd: String) {
        try { w?.write("$cmd\n"); w?.flush() } catch (_: Throwable) {}
    }
}
