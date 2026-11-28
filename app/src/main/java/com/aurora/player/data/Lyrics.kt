package com.aurora.player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class LyricWord(val time: Long, val text: String)
data class LyricLine(val time: Long, val text: String, val words: List<LyricWord> = emptyList())
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean) {
    /** ایندکس خطی که الان خوانده می‌شود. */
    fun indexAt(positionMs: Long): Int {
        if (!synced || lines.isEmpty()) return -1
        var lo = 0
        var hi = lines.lastIndex
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].time <= positionMs) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }
}

/** پارسر LRC استاندارد و Enhanced LRC (زمان‌بندی کلمه‌به‌کلمه). */
object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val offsetTag = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val metaTag = Regex("""^\[[a-zA-Z#]+:.*]$""")

    private fun toMs(m: MatchResult): Long {
        val min = m.groupValues[1].toLong()
        val sec = m.groupValues[2].toLong()
        val frac = m.groupValues[3]
        val ms = if (frac.isEmpty()) 0L else frac.padEnd(3, '0').take(3).toLong()
        return min * 60_000 + sec * 1000 + ms
    }

    fun parse(text: String): Lyrics {
        var offset = 0L
        val timed = ArrayList<LyricLine>()
        val plain = ArrayList<String>()
        for (raw in text.lines()) {
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue
            val off = offsetTag.find(line)
            if (off != null) {
                offset = off.groupValues[1].toLongOrNull() ?: 0L
                continue
            }
            val times = ArrayList<Long>()
            var rest = line
            while (true) {
                val m = timeTag.find(rest) ?: break
                if (m.range.first != 0) break
                times.add(toMs(m))
                rest = rest.substring(m.range.last + 1)
            }
            if (times.isEmpty()) {
                if (metaTag.matches(line)) continue
                plain.add(line)
                continue
            }
            val words = parseWords(rest, times[0])
            val clean = if (words.isEmpty()) rest.trim() else words.joinToString("") { it.text }.trim()
            for (t in times) {
                val shift = t - times[0]
                timed.add(LyricLine(t, clean, words.map { it.copy(time = it.time + shift) }))
            }
        }
        if (timed.isEmpty()) {
            return Lyrics(plain.map { LyricLine(-1L, it) }, synced = false)
        }
        return Lyrics(
            timed.map { l ->
                l.copy(
                    time = (l.time - offset).coerceAtLeast(0),
                    words = l.words.map { w -> w.copy(time = (w.time - offset).coerceAtLeast(0)) },
                )
            }.sortedBy { it.time },
            synced = true,
        )
    }

    private fun parseWords(s: String, lineTime: Long): List<LyricWord> {
        val matches = wordTag.findAll(s).toList()
        if (matches.isEmpty()) return emptyList()
        val out = ArrayList<LyricWord>()
        val head = s.substring(0, matches[0].range.first)
        if (head.isNotBlank()) out.add(LyricWord(lineTime, head))
        matches.forEachIndexed { i, m ->
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else s.length
            val txt = s.substring(m.range.last + 1, end)
            if (txt.isNotEmpty()) out.add(LyricWord(toMs(m), txt))
        }
        return out
    }

    fun formatTime(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        return String.format(Locale.US, "[%02d:%02d.%02d]", t / 60_000, (t % 60_000) / 1000, (t % 1000) / 10)
    }
}

/**
 * متن آهنگ‌ها: ابتدا نسخهٔ ذخیره‌شده در برنامه، سپس فایل .lrc هم‌نام کنار آهنگ.
 */
class LyricsStore(context: Context) {
    private val dir = File(context.filesDir, "lyrics").apply { mkdirs() }
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun loadRaw(song: Song): String? {
        val internal = File(dir, "${song.id}.lrc")
        if (internal.exists()) return runCatching { internal.readText() }.getOrNull()
        if (song.path.isNotEmpty()) {
            val base = song.path.substringBeforeLast('.')
            for (ext in listOf(".lrc", ".LRC", ".Lrc", ".txt")) {
                val f = File(base + ext)
                val txt = runCatching { if (f.canRead()) f.readText() else null }.getOrNull()
                if (!txt.isNullOrBlank()) return txt
            }
        }
        return null
    }

    fun save(songId: Long, text: String) {
        File(dir, "$songId.lrc").writeText(text)
        _version.value++
    }

    fun delete(songId: Long) {
        File(dir, "$songId.lrc").delete()
        _version.value++
    }

    fun exportAll(): JSONObject = JSONObject().apply {
        dir.listFiles()?.forEach { f -> runCatching { put(f.nameWithoutExtension, f.readText()) } }
    }

    fun importAll(o: JSONObject) {
        o.keys().forEach { k -> runCatching { File(dir, "$k.lrc").writeText(o.getString(k)) } }
        _version.value++
    }
}
