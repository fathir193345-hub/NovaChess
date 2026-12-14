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
    @Volatile var processExitCode: Int = -1
    @Volatile var stdoutLine: String = ""

    private var curSkill = -1

    fun init(c: Context): Boolean {
        try {
            val bin = File(c.filesDir, "stockfish")

            try {
                c.assets.open("stockfish").use { input ->
                    assetSize = input.available().toLong()
                }
            } catch (t: Throwable) {
                lastError = "Asset tidak ada di APK: ${t.message}"
                android.util.Log.e("NOVA", lastError!!)
                return false
            }

            if (assetSize < 100_000) {
                lastError = "Asset terlalu kecil ($assetSize B) — compile gagal"
                return false
            }

            if (!bin.exists() || bin.length() != assetSize) {
                try {
                    c.assets.open("stockfish").use { i ->
                        bin.outputStream().use { o -> i.copyTo(o) }
                    }
                    extractedSize = bin.length()
                } catch (t: Throwable) {
                    lastError = "Extract: ${t.message}"
                    return false
                }
            } else {
                extractedSize = bin.length()
            }

            bin.setExecutable(true, false)
            bin.setReadable(true, false)

            if (bin.length() != assetSize) {
                lastError = "Extract corrupt: ${bin.length()} != $assetSize"
                return false
            }

            return tryStartProcess(bin)
        } catch (t: Throwable) {
            lastError = "Init: ${t.message}"
            return false
        }
    }

    private fun tryStartProcess(bin: File): Boolean {
        return try {
            p = ProcessBuilder(bin.absolutePath)
                .redirectErrorStream(true)
                .start()
            w = BufferedWriter(OutputStreamWriter(p!!.outputStream))
            r = BufferedReader(InputStreamReader(p!!.inputStream))

            send("uci")
            val uciResp = readLineWithTimeout(2000)
            android.util.Log.i("NOVA", "UCI resp: $uciResp")

            if (uciResp == null || !uciResp.startsWith("id")) {
                processExitCode = try { p!!.exitValue() } catch (_: Throwable) { -2 }
                val remaining = StringBuilder()
                try {
                    var l: String?
                    while (r!!.readLine().also { l = it } != null && remaining.length < 500) {
                        remaining.append(l).append("|")
                    }
                } catch (_: Throwable) {}
                stdoutLine = remaining.toString().take(300)
                lastError = "Process tidak responsif (exit=$processExitCode). Output: $stdoutLine"
                p?.destroy()
                p = null
                return false
            }

            send("setoption name Threads value 2")
            send("setoption name Hash value 16")
            send("isready")
            readLineWithTimeout(2000)
            ready = true
            lastError = null
            android.util.Log.i("NOVA", "Stockfish ready: ${bin.length()} B")
            true
        } catch (t: Throwable) {
            lastError = "Start: ${t.message}"
            p = null
            false
        }
    }

    private fun readLineWithTimeout(ms: Int): String? {
        return try {
            val reader = r ?: return null
            val future = java.util.concurrent.CompletableFuture<String?>()
            Thread {
                try { future.complete(reader.readLine()) }
                catch (t: Throwable) { future.complete(null) }
            }.start()
            try {
                future.get(ms.toLong(), java.util.concurrent.TimeUnit.MILLISECONDS)
            } catch (_: java.util.concurrent.TimeoutException) { null }
        } catch (_: Throwable) { null }
    }

    fun debugInfo(): String =
        "asset=$assetSize ext=$extractedSize procExit=$processExitCode stdout=$stdoutLine err=${lastError ?: "-"}"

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
