package com.local.ktv

import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.os.SystemClock
import com.local.phoneaudio.Vban
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.security.SecureRandom
import kotlin.concurrent.thread

/** Each foreground session has its own socket, stream name and playback thread. */
internal class PhoneMic(val address: InetAddress, initialVolume: Int) {
    val code = (100000 + SecureRandom().nextInt(900000)).toString()
    @Volatile var volume = initialVolume
    @Volatile var receiving = false
        private set
    @Volatile private var stopped = false
    @Volatile private var socket: DatagramSocket? = null

    fun start(onEnd: (String) -> Unit) {
        thread(name = "KTV phone input") {
            var message = "等待超时，手机话筒已关闭"
            try {
                DatagramSocket(null).use { udp ->
                    socket = udp
                    if (stopped) return@thread
                    udp.bind(InetSocketAddress(address, Vban.PORT))
                    udp.soTimeout = 200
                    // Keep the kernel queue short so delayed audio cannot accumulate.
                    udp.receiveBufferSize = 8192
                    listen(udp)
                }
            } catch (_: java.net.BindException) {
                message = "无法绑定话筒端口 6980，请检查网络或端口占用"
            } catch (_: Exception) {
                message = "话筒连接异常，请检查网络和电视音频输出后重试"
            } finally {
                socket = null
                receiving = false
                if (!stopped) onEnd(message)
            }
        }
    }

    fun stop() {
        stopped = true
        socket?.close()
    }

    private fun listen(udp: DatagramSocket) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val filter = Vban.Filter(code)
        // One extra byte ensures oversized, truncated packets fail validation too.
        val bytes = ByteArray(Vban.MAX_BYTES + 1)
        val packet = DatagramPacket(bytes, bytes.size)
        var last = SystemClock.elapsedRealtime()
        var output: AudioTrack? = null
        var applied = -1
        try {
            while (!stopped) {
                val now = SystemClock.elapsedRealtime()
                if (now - last >= 120000) break
                if (output != null && now - last >= 600) {
                    receiving = false
                    output.release()
                    output = null
                }
                packet.length = bytes.size
                try {
                    udp.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val at = SystemClock.elapsedRealtime()
                if (!filter.accept(bytes, packet.length, packet.address, at)) continue
                last = at
                if (output == null) {
                    output = openTrack(filter.rate, filter.channels)
                    applied = -1
                }
                val level = volume.coerceIn(0, 100)
                if (level != applied) {
                    val gain = level / 100f
                    @Suppress("DEPRECATION")
                    output.setStereoVolume(gain, gain)
                    applied = level
                }
                if (output.playState != AudioTrack.PLAYSTATE_PLAYING) output.play()
                var offset = Vban.HEADER
                while (!stopped && offset < packet.length) {
                    val written = output.write(bytes, offset, packet.length - offset)
                    check(written > 0)
                    offset += written
                }
                receiving = true
            }
        } finally {
            output?.release()
        }
    }

    @Suppress("DEPRECATION")
    private fun openTrack(rate: Int, channels: Int): AudioTrack {
        val mask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioTrack.getMinBufferSize(rate, mask, format)
        check(minimum > 0)
        // Android mixes this stream with IJK accompaniment. No focus request or player restart.
        return AudioTrack(AudioManager.STREAM_MUSIC, rate, mask, format,
            maxOf(minimum, rate / 50 * channels * 2), AudioTrack.MODE_STREAM)
    }
}
