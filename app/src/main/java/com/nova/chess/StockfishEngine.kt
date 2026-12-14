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
    @Volatile var assetSize: Long = -1
    @Volatile var extractedSize: Long = -1

    private var curSkill = -1

    fun init(c: Context): Boolean {
        try {
            val bin = File(c.filesDir, "stockfish")

            try {
                c.assets.open("stockfish").use { input ->
                    assetSize = input.available().toLong()
                }
            } catch (t: Throwable) {
                lastError = "Asset stockfish tidak ada di APK"
                android.util.Log.e("NOVA", lastError!!)
                return false
            }

            if (!bin.exists() || bin.length() < assetSize) {
                try {
                    c.assets.open("stockfish").use { i ->
                        bin.outputStream().use { o -> i.copyTo(o) }
                    }
                    bin.setExecutable(true, false)
                    bin.setReadable(true, false)
                    extractedSize = bin.length()
                } catch (t: Throwable) {
                    lastError = "Extract gagal: ${t.message}"
                    android.util.Log.e("NOVA", lastError!!)
                    return false
                }
            } else {
                extractedSize = bin.length()
                bin.setExecutable(true, false)
            }

            if (bin.length() < 100_000) {
                lastError = "Stockfish kecil (${bin.length()}B) — corrupt"
                return false
            }

            try {
                p = ProcessBuilder(bin.absolutePath)
                    .redirectErrorStream(true)
                    .start()
                w = BufferedWriter(OutputStreamWriter(p!!.outputStream))
                r = BufferedReader(InputStreamReader(p!!.inputStream))
                send("uci")
                send("setoption name Threads value 2")
                send("setoption name Hash value 16")
                send("isready")
                ready = true
                lastError = null
                android.util.Log.i("NOVA", "Stockfish OK: ${bin.length()}B")
                return true
            } catch (t: Throwable) {
                lastError = "Process gagal: ${t.message}"
                android.util.Log.e("NOVA", lastError!!)
                p = null
                return false
            }
        } catch (t: Throwable) {
            lastError = "Init: ${t.message}"
            return false
        }
    }

    fun debugInfo(): String =
        "asset=$assetSize ext=$extractedSize err=${lastError ?: "-"}"

    fun setSkill(level: Int) {
        if (curSkill == level) return
        try {
            send("setoption name Skill Level value ${level.coerceIn(0, 20)}")
            curSkill = level.coerceIn(0, 20)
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
                        Regex("depth (\\d+)").find(l)?.let {
                            lastDepth = it.groupValues[1].toIntOrNull() ?: 0 }
                        Regex("nps (\\d+)").find(l)?.let {
                            lastNps = it.groupValues[1].toIntOrNull() ?: 0 }
                        if (l.contains(" score ")) {
                            Regex("score mate (-?\\d+)").find(l)?.let {
                                lastMate = it.groupValues[1].toIntOrNull() }
                            Regex("score cp (-?\\d+)").find(l)?.let {
                                lastEval = it.groupValues[1].toIntOrNull() }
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
