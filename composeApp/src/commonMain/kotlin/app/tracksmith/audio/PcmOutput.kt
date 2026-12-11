package app.tracksmith.audio

interface PcmOutput {
    fun write(samples: FloatArray)
    fun close()
}

expect fun openPcmOutput(): PcmOutput
