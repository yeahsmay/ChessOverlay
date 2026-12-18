package com.overlay.chess

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter

class UciEngine(private val process: Process) {
    private val writer = OutputStreamWriter(process.outputStream)
    private val reader = BufferedReader(InputStreamReader(process.inputStream))

    data class Analysis(
        val bestMove: String = "",
        val scoreCp: Int = 0,
        val mate: Int = 0,
        val valid: Boolean = false
    )

    init {
        send("uci")
        while (true) {
            val l = reader.readLine() ?: break
            if (l.contains("uciok")) break
        }
        send("isready")
        while (true) {
            val l = reader.readLine() ?: break
            if (l.contains("readyok")) break
        }
    }

    fun send(cmd: String) {
        writer.write("$cmd\n")
        writer.flush()
    }

    fun setStrength(elo: Int, multiPv: Int) {
        send("setoption name UCI_LimitStrength value true")
        send("setoption name UCI_Elo value $elo")
        send("setoption name MultiPV value $multiPv")
    }

    fun analyze(fen: String, depth: Int = 12, multiPv: Int = 3): List<Analysis> {
        send("setoption name MultiPV value $multiPv")
        send("position fen $fen")
        send("go depth $depth")

        val lines = mutableMapOf<Int, Analysis>()
        while (true) {
            val l = reader.readLine() ?: break
            if (l.startsWith("info") && l.contains(" multipv ")) {
                val mpv = l.substringAfter(" multipv ").substringBefore(" ").toIntOrNull() ?: 1
                var a = lines[mpv] ?: Analysis()
                val sc = l.indexOf(" score cp ")
                if (sc >= 0) a = a.copy(scoreCp = l.substring(sc + 10).substringBefore(" ").toIntOrNull() ?: 0)
                val mt = l.indexOf(" score mate ")
                if (mt >= 0) a = a.copy(mate = l.substring(mt + 12).substringBefore(" ").toIntOrNull() ?: 0)
                val pv = l.indexOf(" pv ")
                if (pv >= 0) {
                    val move = l.substring(pv + 4).substringBefore(" ")
                    a = a.copy(bestMove = move, valid = true)
                }
                lines[mpv] = a
            }
            if (l.startsWith("bestmove")) break
        }
        return lines.values.toList()
    }

    fun stop() {
        send("quit")
        process.destroy()
    }
}
