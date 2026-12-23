package com.masud.musicplayer

import java.io.File
import java.io.RandomAccessFile

/** One lyric line. [timeMs] is -1 for unsynced lyrics. */
data class LyricLine(val timeMs: Long, val text: String)

/**
 * Lyrics loader: a sidecar .lrc file next to the song, or embedded USLT (ID3v2) /
 * LYRICS (FLAC Vorbis comment). Synced timestamps are parsed when present.
 */
object Lyrics {

    fun load(song: Song?): List<LyricLine> {
        val path = song?.path ?: return emptyList()
        try {
            val sidecar = sidecarFile(path)
            if (sidecar != null && sidecar.canRead()) {
                val raw = sidecar.readText(Charsets.UTF_8)
                val parsed = parseLrc(raw)
                if (parsed.isNotEmpty()) return parsed
            }
        } catch (_: Throwable) {
            // harmless: optional call, failure is safe to ignore
        }
        val embedded = try {
            embeddedText(path)
        } catch (_: Throwable) {
            null
        }
        if (!embedded.isNullOrBlank()) {
            val parsed = parseLrc(embedded)
            if (parsed.any { it.timeMs >= 0 }) return parsed
            return embedded.lines().map { LyricLine(-1L, it) }.filter { it.text.isNotBlank() }
        }
        return emptyList()
    }

    private fun sidecarFile(path: String): File? {
        val dot = path.lastIndexOf('.')
        val slash = path.lastIndexOf('/')
        if (dot <= slash) return null
        val base = path.substring(0, dot)
        val lower = File("$base.lrc")
        if (lower.exists()) return lower
        val upper = File("$base.LRC")
        return if (upper.exists()) upper else lower
    }

    /** Parses [mm:ss.xx] or [mm:ss] lines. Lines without timecodes get timeMs = -1. */
    fun parseLrc(raw: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        val tagRegex = Regex("^.*?\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            var rest = trimmed
            var found = false
            while (true) {
                val m = tagRegex.matchEntire(rest) ?: break
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val frac = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val ms = min * 60_000L + sec * 1000L + frac
                val text = tagRegex.replaceFirst(rest, "").trim()
                if (text.isNotEmpty()) out.add(LyricLine(ms, text))
                found = true
                rest = ""
                break
            }
            if (!found) {
                // Keep the text of a line that has no timestamp.
                val plain = trimmed.replace(Regex("^\\[[^]]*]"), "").trim()
                if (plain.isNotEmpty() && !plain.startsWith("[")) out.add(LyricLine(-1L, plain))
            }
        }
        val synced = out.filter { it.timeMs >= 0 }
        return if (synced.isNotEmpty()) synced.sortedBy { it.timeMs } else out
    }

    private fun embeddedText(path: String): String? {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return null
        val head = ByteArray(4)
        file.inputStream().use { it.read(head) }
        return when {
            head[0].toInt() == 'I'.code && head[1].toInt() == 'D'.code && head[2].toInt() == '3'.code ->
                id3Lyrics(file)
            head[0].toInt() == 'f'.code && head[1].toInt() == 'L'.code &&
                head[2].toInt() == 'a'.code && head[3].toInt() == 'C'.code ->
                flacLyrics(file)
            else -> null
        }
    }

    private fun id3Lyrics(file: File): String? {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(10)
            raf.readFully(header)
            val major = header[3].toInt() and 0xFF
            if (major < 3 || major > 4) return null
            val size = ((header[6].toInt() and 0x7F) shl 21) or
                ((header[7].toInt() and 0x7F) shl 14) or
                ((header[8].toInt() and 0x7F) shl 7) or
                (header[9].toInt() and 0x7F)
            val limit = size.coerceIn(0, 2 * 1024 * 1024)
            val data = ByteArray(limit)
            var read = 0
            while (read < limit) {
                val n = raf.read(data, read, limit - read)
                if (n <= 0) break
                read += n
            }
            var pos = 0
            if ((header[5].toInt() and 0x40) != 0 && read >= 4) {
                val extSize = if (major == 4) syncSafe(data, 0) else be32(data, 0)
                pos = (extSize + if (major == 4) 0 else 4).coerceAtLeast(0)
            }
            while (pos + 10 <= read) {
                val id = String(data, pos, 4, Charsets.ISO_8859_1)
                if (id == "\u0000\u0000\u0000\u0000") break
                val frameSize = if (major == 4) syncSafe(data, pos + 4) else be32(data, pos + 4)
                if (frameSize <= 0 || pos + 10 + frameSize > read) break
                if (id == "USLT" || id == "ULT") {
                    val enc = data[pos + 10].toInt() and 0xFF
                    val bodyStart = pos + 10 + if (id == "USLT") 4 else 1
                    val bodyLen = pos + 10 + frameSize - bodyStart
                    if (bodyLen > 0) {
                        val body = data.copyOfRange(bodyStart, bodyStart + bodyLen)
                        val text = when (enc) {
                            0, 3 -> String(body, Charsets.UTF_8)
                            1 -> String(body, Charsets.UTF_16)
                            2 -> String(body, Charsets.UTF_16BE)
                            else -> String(body, Charsets.ISO_8859_1)
                        }
                        val content = text.substringAfter('\u0000', text).trim()
                        if (content.isNotEmpty()) return content
                    }
                }
                pos += 10 + frameSize
            }
        }
        return null
    }

    private fun flacLyrics(file: File): String? {
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(4)
            while (raf.filePointer < 2 * 1024 * 1024) {
                val header = raf.read()
                if (header < 0) break
                val last = (header and 0x80) != 0
                val type = header and 0x7F
                val lenBytes = ByteArray(3)
                if (raf.read(lenBytes) < 3) break
                val len = ((lenBytes[0].toInt() and 0xFF) shl 16) or
                    ((lenBytes[1].toInt() and 0xFF) shl 8) or
                    (lenBytes[2].toInt() and 0xFF)
                if (type == 4 && len in 1..(1024 * 1024)) {
                    val block = ByteArray(len)
                    raf.readFully(block)
                    var pos = 0
                    val vendorLen = le32(block, pos)
                    pos += 4 + vendorLen
                    if (pos + 4 > block.size) break
                    val count = le32(block, pos)
                    pos += 4
                    var i = 0
                    while (i < count && pos + 4 <= block.size) {
                        val clen = le32(block, pos)
                        pos += 4
                        if (clen < 0 || pos + clen > block.size) break
                        val entry = String(block, pos, clen, Charsets.UTF_8)
                        pos += clen
                        val eq = entry.indexOf('=')
                        if (eq > 0 && entry.substring(0, eq).uppercase() == "LYRICS") {
                            return entry.substring(eq + 1)
                        }
                        i++
                    }
                } else {
                    raf.seek(raf.filePointer + len)
                }
                if (last) break
            }
        }
        return null
    }

    private fun syncSafe(data: ByteArray, at: Int): Int =
        ((data[at].toInt() and 0x7F) shl 21) or
            ((data[at + 1].toInt() and 0x7F) shl 14) or
            ((data[at + 2].toInt() and 0x7F) shl 7) or
            (data[at + 3].toInt() and 0x7F)

    private fun be32(data: ByteArray, at: Int): Int =
        ((data[at].toInt() and 0xFF) shl 24) or
            ((data[at + 1].toInt() and 0xFF) shl 16) or
            ((data[at + 2].toInt() and 0xFF) shl 8) or
            (data[at + 3].toInt() and 0xFF)

    private fun le32(data: ByteArray, at: Int): Int =
        (data[at].toInt() and 0xFF) or
            ((data[at + 1].toInt() and 0xFF) shl 8) or
            ((data[at + 2].toInt() and 0xFF) shl 16) or
            ((data[at + 3].toInt() and 0xFF) shl 24)
}
