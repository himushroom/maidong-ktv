package com.local.phoneaudio

import java.net.Inet4Address
import java.net.InetAddress

/** VBAN Audio, PCM16 little endian, 1–2 channels. */
object Vban {
    const val PORT = 6980
    const val HEADER = 28
    const val MAX_BYTES = HEADER + 256 * 4
    const val FRAMES = 240 // 5 ms at 48 kHz

    fun privateAddress(input: String): InetAddress? {
        val parts = input.split('.')
        if (parts.size != 4) return null
        val bytes = ByteArray(4)
        for ((i, part) in parts.withIndex()) {
            val value = part.toIntOrNull() ?: return null
            if (value !in 0..255 || value.toString() != part) return null
            bytes[i] = value.toByte()
        }
        return InetAddress.getByAddress(bytes).takeIf(::isLocal)
    }

    fun isLocal(ip: InetAddress): Boolean = ip is Inet4Address && ip.isSiteLocalAddress

    fun newPacket(code: String): ByteArray {
        require(code.matches(Regex("[0-9]{6}")))
        val packet = ByteArray(HEADER + FRAMES * 2)
        "VBAN".toByteArray().copyInto(packet)
        packet[4] = 3
        packet[5] = (FRAMES - 1).toByte()
        packet[6] = 0
        packet[7] = 1
        code.toByteArray().copyInto(packet, 8)
        return packet
    }

    fun sequence(packet: ByteArray, number: Int) {
        for (i in 0..3) packet[24 + i] = (number ushr (i * 8)).toByte()
    }

    private fun ByteArray.u8(index: Int) = this[index].toInt() and 255

    /** One sender at a time. After a gap a restarted phone may begin at frame zero. */
    class Filter(code: String) {
        private val expected = newPacket(code)
        private var owner: InetAddress? = null
        private var lastSequence = 0
        private var lastTime = 0L
        var rate = 0
            private set
        var channels = 0
            private set

        fun accept(data: ByteArray, size: Int, from: InetAddress, nowMs: Long): Boolean {
            if (size !in HEADER..minOf(data.size, MAX_BYTES) || !isLocal(from)) return false
            for (i in 0..3) if (data[i] != expected[i]) return false
            for (i in 8..14) if (data[i] != expected[i]) return false // name + NUL
            val hz = when (data.u8(4)) {
                3 -> 48000
                16 -> 44100
                9 -> 32000
                2 -> 24000
                15 -> 22050
                8 -> 16000
                else -> return false
            }
            val count = data.u8(6) + 1
            if (count !in 1..2 || data.u8(7) != 1) return false
            if (size != HEADER + (data.u8(5) + 1) * count * 2) return false
            val seq = data.u8(24) or (data.u8(25) shl 8) or
                (data.u8(26) shl 16) or (data.u8(27) shl 24)
            if (owner != null && nowMs - lastTime < 1200) {
                // Signed modular difference also handles the 32-bit counter wrapping.
                if (owner != from || rate != hz || channels != count || seq - lastSequence <= 0) return false
            }
            lastTime = nowMs
            owner = from
            rate = hz
            channels = count
            lastSequence = seq
            return true
        }
    }
}
