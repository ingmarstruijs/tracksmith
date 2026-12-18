package app.tracksmith.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal actual fun startNativeAudio(
    onFrames: (input: FloatArray, output: FloatArray, frames: Int) -> Unit,
): Int = NativeBridge.start(onFrames)

internal actual fun stopNativeAudio() {
    NativeBridge.stop()
}

internal actual fun captureDeviceName(): String? = NativeBridge.captureName()

internal object NativeBridge {
    private const val CAPACITY = 4096
    private val outputBuffer: ByteBuffer = direct(CAPACITY)
    private val inputBuffer: ByteBuffer = direct(CAPACITY)
    private val input = FloatArray(CAPACITY)
    private val output = FloatArray(CAPACITY)

    @Volatile
    private var onFrames: ((FloatArray, FloatArray, Int) -> Unit)? = null

    private var loaded: Boolean = false
    private var running: Boolean = false

    fun start(callback: (FloatArray, FloatArray, Int) -> Unit): Int {
        onFrames = callback
        val mode = try {
            load()
            nativeStart(outputBuffer, inputBuffer, CAPACITY)
        } catch (_: UnsatisfiedLinkError) {
            0
        } catch (_: Exception) {
            0
        }
        running = mode > 0
        if (!running) onFrames = null
        return mode
    }

    fun stop() {
        if (!running) return
        running = false
        onFrames = null
        try {
            nativeStop()
        } catch (_: Exception) {
        }
    }

    @JvmStatic
    fun onAudio(frames: Int) {
        val count = frames.coerceIn(0, CAPACITY)
        val callback = onFrames ?: return
        val incoming = inputBuffer.asFloatBuffer()
        for (index in 0 until count) input[index] = incoming.get(index)
        callback(input, output, count)
        val outgoing = outputBuffer.asFloatBuffer()
        for (index in 0 until count) outgoing.put(index, output[index])
    }

    private fun load() {
        if (loaded) return
        val configured = System.getProperty("tracksmith.native")
        if (!configured.isNullOrBlank() && File(configured).isFile) {
            System.load(configured)
        } else {
            val beside = File("composeApp/build/native/tracksmith_audio.dll")
            if (beside.isFile) System.load(beside.absolutePath) else System.loadLibrary("tracksmith_audio")
        }
        loaded = true
    }

    private fun direct(frames: Int): ByteBuffer =
        ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())

    @JvmStatic
    private external fun nativeStart(output: ByteBuffer, input: ByteBuffer, capacity: Int): Int

    fun captureName(): String? {
        if (!running) return null
        return try {
            nativeCaptureName()
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    private external fun nativeStop()

    @JvmStatic
    private external fun nativeCaptureName(): String?
}
