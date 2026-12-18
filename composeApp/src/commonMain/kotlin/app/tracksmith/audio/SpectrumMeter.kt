package app.tracksmith.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class SpectrumMeter {
    private val size = 256
    private val bandCount = 16
    private val sampleRate = 48_000
    private val window = FloatArray(size)
    private val real = FloatArray(size)
    private val imag = FloatArray(size)
    private val hann = FloatArray(size) { index ->
        (0.5 - 0.5 * cos(2.0 * PI * index / (size - 1))).toFloat()
    }
    private val edges = intArrayOf(
        40, 80, 160, 300, 500, 800, 1_200, 1_800,
        2_500, 3_500, 5_000, 7_000, 9_000, 11_000, 14_000, 17_000, 20_000,
    )
    private val levels = FloatArray(bandCount)
    private var filled = 0
    private var lastPublish = 0L
    private val _bands = MutableStateFlow(FloatArray(bandCount))
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    fun push(sample: Float) {
        window[filled] = sample
        filled += 1
        if (filled < size) return
        filled = 0
        analyze()
        val now = System.nanoTime()
        if (now - lastPublish < 32_000_000L) return
        lastPublish = now
        _bands.value = levels.copyOf()
    }

    fun peek(): FloatArray = levels.copyOf()

    private fun analyze() {
        for (index in 0 until size) {
            real[index] = window[index] * hann[index]
            imag[index] = 0f
        }
        transform(real, imag)
        val scale = size / 4f
        for (band in 0 until bandCount) {
            val start = bin(edges[band])
            val end = bin(edges[band + 1]).coerceAtLeast(start + 1)
            var peak = 0f
            for (bin in start until end) {
                val mag = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin]) / scale
                if (mag > peak) peak = mag
            }
            val shaped = (peak * 1.6f).coerceIn(0f, 1f)
            levels[band] = if (shaped > levels[band]) shaped else levels[band] * 0.82f
        }
    }

    private fun bin(hz: Int): Int = (hz * size / sampleRate).coerceIn(1, size / 2 - 1)

    private fun transform(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val swapRe = re[i]
                re[i] = re[j]
                re[j] = swapRe
                val swapIm = im[i]
                im[i] = im[j]
                im[j] = swapIm
            }
        }
        var length = 2
        while (length <= n) {
            val angle = -2.0 * PI / length
            val stepRe = cos(angle).toFloat()
            val stepIm = sin(angle).toFloat()
            var start = 0
            while (start < n) {
                var turnRe = 1f
                var turnIm = 0f
                for (offset in 0 until length / 2) {
                    val evenRe = re[start + offset]
                    val evenIm = im[start + offset]
                    val oddIndex = start + offset + length / 2
                    val oddRe = re[oddIndex] * turnRe - im[oddIndex] * turnIm
                    val oddIm = re[oddIndex] * turnIm + im[oddIndex] * turnRe
                    re[start + offset] = evenRe + oddRe
                    im[start + offset] = evenIm + oddIm
                    re[oddIndex] = evenRe - oddRe
                    im[oddIndex] = evenIm - oddIm
                    val nextRe = turnRe * stepRe - turnIm * stepIm
                    turnIm = turnRe * stepIm + turnIm * stepRe
                    turnRe = nextRe
                }
                start += length
            }
            length = length shl 1
        }
    }
}
