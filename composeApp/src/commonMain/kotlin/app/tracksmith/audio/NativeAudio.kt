package app.tracksmith.audio

internal expect fun startNativeAudio(
    onFrames: (input: FloatArray, output: FloatArray, frames: Int) -> Unit,
): Int

internal expect fun stopNativeAudio()

internal interface MicReader {
    fun poll(into: FloatArray): Int
    fun close()
}

internal expect fun openMicReader(): MicReader?

internal expect fun describeMic(): String

internal expect fun captureDeviceName(): String?
