package app.tracksmith.persist

import app.tracksmith.domain.Project

object BenchCode {
    fun of(project: Project): String = ofText(ProjectCodec.encode(project))

    fun ofText(text: String): String {
        var hash = 2166136261u
        for (byte in text.encodeToByteArray()) {
            hash = hash xor byte.toUByte().toUInt()
            hash *= 16777619u
        }
        return hash.toString(16).uppercase().padStart(8, '0').takeLast(8)
    }
}
