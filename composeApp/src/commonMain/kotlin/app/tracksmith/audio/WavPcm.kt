package app.tracksmith.audio

object WavPcm {
    fun decode(bytes: ByteArray): FloatArray? {
        if (bytes.size < 44) return null
        if (text(bytes, 0, 4) != "RIFF" || text(bytes, 8, 4) != "WAVE") return null
        var offset = 12
        var format = 1
        var channels = 1
        var rate = 48_000
        var bits = 16
        var dataStart = -1
        var dataSize = 0
        while (offset + 8 <= bytes.size) {
            val id = text(bytes, offset, 4)
            val size = int32(bytes, offset + 4)
            val start = offset + 8
            if (size < 0 || start > bytes.size) break
            val end = (start + size).coerceAtMost(bytes.size)
            when (id) {
                "fmt " -> if (end >= start + 16) {
                    format = int16(bytes, start)
                    channels = int16(bytes, start + 2)
                    rate = int32(bytes, start + 4)
                    bits = int16(bytes, start + 14)
                }
                "data" -> {
                    dataStart = start
                    dataSize = end - start
                }
            }
            offset = start + size + (size and 1)
        }
        if (dataStart < 0 || channels !in 1..2 || rate <= 0) return null
        if (format != 1 && format != 3) return null
        val frames = unpack(bytes, dataStart, dataSize, format, channels, bits) ?: return null
        return resample(frames, rate, 48_000)
    }

    fun encode(frames: FloatArray): ByteArray {
        val dataBytes = frames.size * 2
        val out = ByteArray(44 + dataBytes)
        writeText(out, 0, "RIFF")
        write32(out, 4, 36 + dataBytes)
        writeText(out, 8, "WAVE")
        writeText(out, 12, "fmt ")
        write32(out, 16, 16)
        write16(out, 20, 1)
        write16(out, 22, 1)
        write32(out, 24, 48_000)
        write32(out, 28, 48_000 * 2)
        write16(out, 32, 2)
        write16(out, 34, 16)
        writeText(out, 36, "data")
        write32(out, 40, dataBytes)
        for (index in frames.indices) {
            val value = (frames[index].coerceIn(-1f, 1f) * 32767f).toInt()
            out[44 + index * 2] = (value and 0xFF).toByte()
            out[45 + index * 2] = ((value shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun unpack(
        bytes: ByteArray,
        start: Int,
        size: Int,
        format: Int,
        channels: Int,
        bits: Int,
    ): FloatArray? {
        val bytesPerSample = when {
            format == 3 && bits == 32 -> 4
            format == 1 && bits == 16 -> 2
            format == 1 && bits == 24 -> 3
            format == 1 && bits == 8 -> 1
            else -> return null
        }
        val frameBytes = bytesPerSample * channels
        if (frameBytes <= 0) return null
        val count = size / frameBytes
        val frames = FloatArray(count)
        var cursor = start
        for (index in 0 until count) {
            var mixed = 0f
            repeat(channels) {
                mixed += readSample(bytes, cursor, format, bits)
                cursor += bytesPerSample
            }
            frames[index] = (mixed / channels).coerceIn(-1f, 1f)
        }
        return frames
    }

    private fun readSample(bytes: ByteArray, offset: Int, format: Int, bits: Int): Float {
        if (format == 3) {
            val bitsInt = int32(bytes, offset)
            return Float.fromBits(bitsInt)
        }
        return when (bits) {
            8 -> ((bytes[offset].toInt() and 0xFF) - 128) / 128f
            24 -> {
                val value = (bytes[offset].toInt() and 0xFF) or
                    ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                    ((bytes[offset + 2].toInt() and 0xFF) shl 16)
                val signed = if (value and 0x800000 != 0) value or -0x1000000 else value
                signed / 8388608f
            }
            else -> {
                val value = (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
                val signed = if (value and 0x8000 != 0) value or -0x10000 else value
                signed / 32768f
            }
        }
    }

    private fun resample(frames: FloatArray, from: Int, to: Int): FloatArray {
        if (from == to || frames.isEmpty()) return frames
        val outCount = (frames.size.toLong() * to / from).toInt().coerceAtLeast(1)
        val out = FloatArray(outCount)
        val step = from.toDouble() / to
        var position = 0.0
        for (index in out.indices) {
            val left = position.toInt().coerceIn(0, frames.lastIndex)
            val right = (left + 1).coerceAtMost(frames.lastIndex)
            val fraction = (position - left).toFloat()
            out[index] = frames[left] * (1f - fraction) + frames[right] * fraction
            position += step
        }
        return out
    }

    private fun text(bytes: ByteArray, offset: Int, length: Int): String =
        bytes.decodeToString(offset, offset + length)

    private fun int16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun int32(bytes: ByteArray, offset: Int): Int =
        int16(bytes, offset) or (int16(bytes, offset + 2) shl 16)

    private fun writeText(bytes: ByteArray, offset: Int, text: String) {
        text.encodeToByteArray().copyInto(bytes, offset)
    }

    private fun write16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xFF).toByte()
        bytes[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    private fun write32(bytes: ByteArray, offset: Int, value: Int) {
        write16(bytes, offset, value)
        write16(bytes, offset + 2, value shr 16)
    }
}
