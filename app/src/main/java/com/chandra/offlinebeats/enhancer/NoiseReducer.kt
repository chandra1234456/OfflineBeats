package com.chandra.offlinebeats.enhancer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Gentle, streaming noise reduction for steady background noise (tape hiss, hum floor, static).
 *
 * How it works (spectral gating):
 * 1. The stereo signal is cut into overlapping 2048-sample frames (75% overlap, Hann window) and
 *    turned into frequencies with an FFT. Left and right share one complex FFT (one in the real part,
 *    one in the imaginary part), which halves the work.
 * 2. For every frequency bin a **noise floor** is tracked with minimum statistics: it follows the
 *    quietest level quickly and rises only slowly (≈3 dB/s). Steady hiss sits at that floor all the
 *    time; vocals and instruments rise above it and pass through.
 * 3. Each bin gets a gain from how far it is above the floor (Wiener-style), smoothed across
 *    neighbouring bins and over time to avoid "musical noise", and never below [floorDb] so music is
 *    not hollowed out.
 * 4. The frames are turned back into audio and overlap-added.
 *
 * Memory use is fixed (a few frames), whatever the song length.
 *
 * @param strength 0 (off) … 1 (strongest). Even 1 is deliberately moderate.
 */
class NoiseReducer(sampleRate: Int, strength: Float) {

    private val n = FRAME
    private val hop = FRAME / 4
    private val half = n / 2
    private val s = strength.coerceIn(0f, 1f)

    // Over-subtraction and the lowest gain allowed (−6 dB at weakest, −18 dB at strongest).
    private val alpha = 1f + 2f * s
    private val minGain = 10f.pow(-(6f + 12f * s) / 20f)

    // Noise floor may rise ~3 dB per second.
    private val framesPerSecond = sampleRate.toFloat() / hop
    private val rise = 10f.pow(3f / 10f / framesPerSecond)

    // Leave the lowest bins (< 60 Hz: kick drum, bass fundamentals) a little gentler.
    private val lowBins = max(1, (60f * n / sampleRate).toInt())

    private val window = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / n)).toFloat() }
    // Hann analysis × Hann synthesis at 75 % overlap sums to 1.5.
    private val norm = 1f / 1.5f

    private val fft = Fft(n)
    private val re = FloatArray(n)
    private val im = FloatArray(n)

    private val inL = FloatArray(n)
    private val inR = FloatArray(n)
    private val olaL = FloatArray(n)
    private val olaR = FloatArray(n)
    private var filled = 0

    private val noiseL = FloatArray(half + 1)
    private val noiseR = FloatArray(half + 1)
    private val smoothL = FloatArray(half + 1)
    private val smoothR = FloatArray(half + 1)
    private val gainL = FloatArray(half + 1) { 1f }
    private val gainR = FloatArray(half + 1) { 1f }
    private val rawL = FloatArray(half + 1)
    private val rawR = FloatArray(half + 1)
    private var frames = 0

    // Output is delayed by n - hop samples; that many leading samples are dropped.
    private var skip = n - hop
    private var pushed = 0L
    private var emitted = 0L

    /**
     * Adds [count] stereo frames from [left]/[right] and calls [sink] with processed audio
     * (possibly none yet, possibly more than one block).
     */
    fun process(left: FloatArray, right: FloatArray, count: Int, sink: (FloatArray, FloatArray, Int) -> Unit) {
        pushed += count
        feed(left, right, count, sink)
    }

    private fun feed(left: FloatArray, right: FloatArray, count: Int, sink: (FloatArray, FloatArray, Int) -> Unit) {
        var i = 0
        while (i < count) {
            val take = min(hop - filled, count - i)
            System.arraycopy(left, i, inL, n - hop + filled, take)
            System.arraycopy(right, i, inR, n - hop + filled, take)
            filled += take
            i += take
            if (filled == hop) {
                runFrame(sink)
                filled = 0
            }
        }
    }

    /** Pushes silence through so the delayed tail comes out; output then matches input length. */
    fun flush(sink: (FloatArray, FloatArray, Int) -> Unit) {
        val zeros = FloatArray(hop)
        var guard = n / hop + 2
        while (emitted < pushed && guard-- > 0) feed(zeros, zeros, hop, sink) // padding is not counted as input
    }

    private val outL = FloatArray(hop)
    private val outR = FloatArray(hop)

    private fun runFrame(sink: (FloatArray, FloatArray, Int) -> Unit) {
        for (k in 0 until n) {
            re[k] = inL[k] * window[k]
            im[k] = inR[k] * window[k]
        }
        fft.transform(re, im, inverse = false)

        // Split the shared spectrum into left and right, measure power per bin.
        for (k in 0..half) {
            val j = (n - k) % n
            val lr = (re[k] + re[j]) * 0.5f; val li = (im[k] - im[j]) * 0.5f
            val rr = (im[k] + im[j]) * 0.5f; val ri = -(re[k] - re[j]) * 0.5f
            rawL[k] = lr * lr + li * li
            rawR[k] = rr * rr + ri * ri
        }
        updateGains(rawL, smoothL, noiseL, gainL)
        updateGains(rawR, smoothR, noiseR, gainR)
        frames++

        for (k in 0..half) {
            val j = (n - k) % n
            val lr = (re[k] + re[j]) * 0.5f * gainL[k]; val li = (im[k] - im[j]) * 0.5f * gainL[k]
            val rr = (im[k] + im[j]) * 0.5f * gainR[k]; val ri = -(re[k] - re[j]) * 0.5f * gainR[k]
            re[k] = lr - ri; im[k] = li + rr
            if (j != k) { re[j] = lr + ri; im[j] = -li + rr }
        }
        fft.transform(re, im, inverse = true)

        for (k in 0 until n) {
            olaL[k] += re[k] * window[k] * norm
            olaR[k] += im[k] * window[k] * norm
        }
        // Emit the finished first hop, then slide everything left by one hop.
        System.arraycopy(olaL, 0, outL, 0, hop)
        System.arraycopy(olaR, 0, outR, 0, hop)
        System.arraycopy(olaL, hop, olaL, 0, n - hop); olaL.fill(0f, n - hop, n)
        System.arraycopy(olaR, hop, olaR, 0, n - hop); olaR.fill(0f, n - hop, n)
        System.arraycopy(inL, hop, inL, 0, n - hop)
        System.arraycopy(inR, hop, inR, 0, n - hop)

        var start = 0
        if (skip > 0) { start = min(skip, hop); skip -= start }
        val wanted = (pushed - emitted).coerceAtLeast(0)
        val count = min((hop - start).toLong(), wanted).toInt()
        if (count > 0) {
            if (start > 0) {
                System.arraycopy(outL, start, outL, 0, count)
                System.arraycopy(outR, start, outR, 0, count)
            }
            emitted += count
            sink(outL, outR, count)
        }
    }

    private fun updateGains(power: FloatArray, smooth: FloatArray, noise: FloatArray, gain: FloatArray) {
        for (k in 0..half) {
            // Average of three neighbouring bins: steadier decisions, less "warble".
            val p = (power[max(0, k - 1)] + power[k] + power[min(half, k + 1)]) / 3f
            smooth[k] = if (frames == 0) p else 0.9f * smooth[k] + 0.1f * p
            noise[k] = when {
                // Digital silence (song intros, the start-up padding) says nothing about the noise.
                smooth[k] < SILENCE || frames < n / hop -> noise[k] // and frames still part padding
                noise[k] == 0f || smooth[k] < noise[k] -> smooth[k]
                else -> noise[k] * rise
            }
        }
        for (k in 0..half) {
            val p = (power[max(0, k - 1)] + power[k] + power[min(half, k + 1)]) / 3f + 1e-12f
            val over = if (k < lowBins) alpha * 0.5f else alpha
            // The tracked minimum sits below the true average noise level; BIAS corrects for that.
            var g = 1f - over * BIAS * noise[k] / p
            g = max(minGain, g)
            // Open quickly for transients, close slowly so reverb tails stay natural.
            g = if (g > gain[k]) 0.4f * gain[k] + 0.6f * g else 0.7f * gain[k] + 0.3f * g
            gain[k] = g.coerceIn(minGain, 1f)
        }
    }

    companion object {
        const val FRAME = 2048
        private const val BIAS = 2.2f
        /** Per-bin power treated as silence (about −100 dBFS). */
        private const val SILENCE = 1e-6f
    }
}

/** In-place iterative radix-2 complex FFT. */
internal class Fft(private val n: Int) {
    private val levels = Integer.numberOfTrailingZeros(n)
    private val cosT = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }
    private val rev = IntArray(n) { Integer.reverse(it) ushr (32 - levels) }

    init {
        require(n > 1 && n and (n - 1) == 0) { "FFT size must be a power of two" }
    }

    fun transform(re: FloatArray, im: FloatArray, inverse: Boolean) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        val sign = if (inverse) 1f else -1f
        var size = 2
        while (size <= n) {
            val halfSize = size / 2
            val step = n / size
            var i = 0
            while (i < n) {
                var k = 0
                for (j in i until i + halfSize) {
                    val c = cosT[k]; val s = sign * sinT[k]
                    val l = j + halfSize
                    val tr = re[l] * c - im[l] * s
                    val ti = re[l] * s + im[l] * c
                    re[l] = re[j] - tr; im[l] = im[j] - ti
                    re[j] += tr; im[j] += ti
                    k += step
                }
                i += size
            }
            size *= 2
        }
        if (inverse) {
            val scale = 1f / n
            for (i in 0 until n) { re[i] *= scale; im[i] *= scale }
        }
    }
}

/** Root-mean-square level of a block, for tests and meters. */
internal fun rms(x: FloatArray, count: Int): Float {
    var sum = 0.0
    for (i in 0 until count) sum += x[i] * x[i]
    return sqrt(sum / max(1, count)).toFloat()
}
