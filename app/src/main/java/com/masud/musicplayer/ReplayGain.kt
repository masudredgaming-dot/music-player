package com.masud.musicplayer

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads ReplayGain track gain (dB) from ID3v2 (MP3) TXXX frames or FLAC Vorbis comments.
 * Files without such tags return 0, so nothing changes for them.
 */
object ReplayGain {

    fun readTrackGainDb(path: String?): Float {
        if (path.isNullOrBlank()) return 0f
        return try {
            val file = File(path)
            if (!file.exists() || !file.canRead()) return 0f
            val head = ByteArray(10)
            File(path).inputStream().use { it.read(head) }
            when {
                head[0].toInt() == 'I'.code && head[1].toInt() == 'D'.code && head[2].toInt() == '3'.code ->
                    readId3(file)
                head[0].toInt() == 'f'.code && head[1].toInt() == 'L'.code &&
                    head[2].toInt() == 'a'.code && head[3].toInt() == 'C'.code ->
                    readFlac(file)
                else -> 0f
            }
        } catch (_: Throwable) {
            0f
        }
    }

    private fun readId3(file: File): Float {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(10)
            raf.readFully(header)
            val major = header[3].toInt() and 0xFF
            if (major < 3 || major > 4) return 0f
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
            // Skip extended header when present.
            if ((header[5].toInt() and 0x40) != 0 && read >= 4) {
                val extSize = if (major == 4) syncSafe(data, 0) else be32(data, 0)
                pos = (extSize + if (major == 4) 0 else 4).coerceAtLeast(0)
            }
            while (pos + 10 <= read) {
                val id = String(data, pos, 4, Charsets.ISO_8859_1)
                if (id == "\u0000\u0000\u0000\u0000") break
                val frameSize = if (major == 4) syncSafe(data, pos + 4) else be32(data, pos + 4)
                if (frameSize <= 0 || pos + 10 + frameSize > read) break
                if (id == "TXXX") {
                    val gain = parseTxxx(data, pos + 10, frameSize)
                    if (gain != 0f) return gain
                }
                pos += 10 + frameSize
            }
        }
        return 0f
    }

    private fun parseTxxx(data: ByteArray, offset: Int, length: Int): Float {
        if (length <= 1) return 0f
        val enc = data[offset].toInt() and 0xFF
        val body = data.copyOfRange(offset + 1, offset + length)
        val text = when (enc) {
            0, 3 -> String(body, Charsets.UTF_8)
            1 -> String(body, Charsets.UTF_16)
            2 -> String(body, Charsets.UTF_16BE)
            else -> String(body, Charsets.ISO_8859_1)
        }
        val parts = text.split('\u0000')
        for (i in parts.indices) {
            val key = parts[i].trim().uppercase()
            if (key.contains("REPLAYGAIN_TRACK_GAIN")) {
                val value = parts.getOrNull(i + 1)?.takeIf { it.isNotBlank() }
                    ?: parts[i].substringAfter(':', "")
                return parseDb(value)
            }
        }
        return 0f
    }

    private fun readFlac(file: File): Float {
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
                    val gain = parseVorbis(block)
                    if (gain != 0f) return gain
                } else {
                    raf.seek(raf.filePointer + len)
                }
                if (last) break
            }
        }
        return 0f
    }

    private fun parseVorbis(block: ByteArray): Float {
        var pos = 0
        if (pos + 4 > block.size) return 0f
        val vendorLen = le32(block, pos)
        pos += 4 + vendorLen
        if (pos + 4 > block.size) return 0f
        val count = le32(block, pos)
        pos += 4
        var i = 0
        while (i < count && pos + 4 <= block.size) {
            val len = le32(block, pos)
            pos += 4
            if (len < 0 || pos + len > block.size) break
            val entry = String(block, pos, len, Charsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0) {
                val key = entry.substring(0, eq).uppercase()
                if (key.contains("REPLAYGAIN_TRACK_GAIN")) {
                    return parseDb(entry.substring(eq + 1))
                }
            }
            i++
        }
        return 0f
    }

    private fun parseDb(raw: String?): Float {
        if (raw.isNullOrBlank()) return 0f
        val s = raw.trim().removeSuffix("dB").removeSuffix("db").trim()
        val value = s.toFloatOrNull() ?: return 0f
        return value.coerceIn(-24f, 24f)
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
        ByteBuffer.wrap(data, at, 4).order(ByteOrder.LITTLE_ENDIAN).int
}
