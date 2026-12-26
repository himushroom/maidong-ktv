package com.local.ktv

import com.local.phoneaudio.Vban
import java.net.InetAddress
import kotlin.math.sqrt

/** One 24 kHz mono timeline shared by the browser and VBAN inputs. Times are monotonic ms. */
internal class MicMixer(private val code: String) {
    companion object {
        const val LIMIT = 4
        const val RATE = 24000
        const val BLOCK = RATE / 100 // 10 ms
        const val TIMEOUT = 800L
        private const val CAPACITY = 6 * BLOCK
    }

    private class Input(val filter: Vban.Filter? = null) {
        var last = 0L
        var sequence = -1L
        private val queue = ShortArray(CAPACITY)
        private var read = 0
        private var size = 0
        private var ticks = 0
        private var sum = 0L

        private fun sample(bytes: ByteArray, i: Int) =
            (bytes[i].toInt() and 255) or (bytes[i + 1].toInt() shl 8)

        fun append(bytes: ByteArray, offset: Int, end: Int, rate: Int, channels: Int) {
            var i = offset
            while (i < end) {
                val left = sample(bytes, i)
                val mono = if (channels == 1) left else (left + sample(bytes, i + 2)) / 2
                i += channels * 2
                if (rate == RATE) {
                    enqueue(mono)
                    continue
                }
                // Area-weighted resampling. Carry fractional samples across packet boundaries.
                var remaining = RATE
                while (remaining > 0) {
                    val weight = minOf(remaining, rate - ticks)
                    sum += mono.toLong() * weight
                    ticks += weight
                    remaining -= weight
                    if (ticks == rate) {
                        enqueue((sum / rate).toInt())
                        ticks = 0
                        sum = 0
                    }
                }
            }
        }

        private fun enqueue(value: Int) {
            // Keep recent audio, not a growing delay after a burst of late packets.
            if (size == CAPACITY) {
                read = (read + BLOCK) % CAPACITY
                size -= BLOCK
            }
            queue[(read + size) % CAPACITY] = value.toShort()
            size++
        }

        fun addTo(accumulator: IntArray) {
            val count = minOf(size, BLOCK)
            for (i in 0 until count) {
                accumulator[i] += queue[read].toInt()
                read = (read + 1) % CAPACITY
            }
            size -= count
        }
    }

    private val inputs = HashMap<String, Input>()
    private val sum = IntArray(BLOCK)
    @Volatile var activeCount = 0
        private set
    @Volatile var lastAudio = 0L
        private set

    private fun expire(now: Long) {
        val it = inputs.values.iterator()
        while (it.hasNext()) {
            if (now - it.next().last >= TIMEOUT) it.remove()
        }
        activeCount = inputs.size
    }

    private fun accept(id: String, input: Input, now: Long) {
        input.last = now
        inputs[id] = input
        activeCount = inputs.size
        lastAudio = now
    }

    /** Return zero only when full. Old and duplicate requests never occupy extra slots. */
    @Synchronized fun web(id: String, sequence: Long, pcm: ByteArray, now: Long): Int {
        require(pcm.size == BLOCK * 4)
        expire(now)
        val key = "web:$id"
        val input = inputs[key] ?: if (inputs.size < LIMIT) Input() else return 0
        if (sequence > input.sequence) {
            input.sequence = sequence
            input.append(pcm, 0, pcm.size, RATE, 1)
            accept(key, input, now)
        }
        return inputs.size
    }

    @Synchronized fun udp(ip: InetAddress, port: Int, bytes: ByteArray, length: Int, now: Long): Boolean {
        expire(now)
        val key = "udp:${ip.hostAddress}:$port"
        val input = inputs[key] ?: if (inputs.size < LIMIT) Input(Vban.Filter(code)) else return false
        val filter = checkNotNull(input.filter)
        if (!filter.accept(bytes, length, ip, now)) return false
        input.append(bytes, Vban.HEADER, length, filter.rate, filter.channels)
        accept(key, input, now)
        return true
    }

    /** Never block playback waiting for a slow phone. Missing data contributes silence. */
    @Synchronized fun render(out: ShortArray, now: Long): Boolean {
        expire(now)
        if (inputs.isEmpty()) return false
        sum.fill(0)
        for (input in inputs.values) input.addTo(sum)
        // Normalize for independent voices and limit coincident peaks without PCM wraparound.
        val gain = 1.0 / sqrt(inputs.size.toDouble())
        for (i in sum.indices) {
            out[i] = (sum[i] * gain).toInt().coerceIn(-32768, 32767).toShort()
        }
        return true
    }
}
