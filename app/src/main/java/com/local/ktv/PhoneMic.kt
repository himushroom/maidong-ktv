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

    @Volatile var web: WebMicServer? = null
        private set
    @Volatile var webError = false
        private set
    @Volatile var allowCertificate = false
        set(value) {
            if (field && !value) waitingSince = SystemClock.elapsedRealtime()
            field = value
        }
    @Volatile private var waitingSince = 0L
    @Volatile private var last = 0L
    private var owner = ""
    private var sequence = -1L
    private var output: AudioTrack? = null
    private var applied = -1

    fun start(context: android.content.Context, onEnd: (String) -> Unit) {
        last = SystemClock.elapsedRealtime()
        thread(name = "KTV HTTPS setup") {
            try {
                if (android.os.Build.VERSION.SDK_INT < 21) {
                    webError = true
                    return@thread
                }
                val ip = checkNotNull(address.hostAddress)
                val identity = MicIdentity.load(context.noBackupFilesDir, ip)
                val pages = listOf("index.html", "mic.css", "mic.js", "capture.js").associate {
                    val path = if (it == "index.html") "/" else "/$it"
                    path to context.assets.open("phone/$it").bufferedReader().use { file -> file.readText() }
                }
                if (stopped) return@thread
                val server = WebMicServer(ip, identity, pages, { peer, seq, pcm ->
                    play("web:$peer", seq, 24000, 1, pcm, 0, pcm.size)
                })
                server.start(6000, true)
                web = server
                if (stopped) closeWeb()
            } catch (error: Exception) {
                android.util.Log.w("PhoneMic", "HTTPS initialization failed", error)
                webError = true
            } catch (error: LinkageError) {
                webError = true
            }
        }
        thread(name = "KTV phone input") {
            var message = "等待超时，手机话筒已关闭"
            try {
                DatagramSocket(null).use { udp ->
                    socket = udp
                    if (stopped) return@thread
                    udp.bind(InetSocketAddress(address, Vban.PORT))
                    udp.soTimeout = 200
                    udp.receiveBufferSize = 8192
                    listen(udp)
                }
            } catch (_: java.net.BindException) {
                message = "无法绑定话筒端口 6980，请检查网络或端口占用"
            } catch (_: Exception) {
                message = "话筒连接异常，请检查网络和电视音频输出后重试"
            } finally {
                socket = null
                val notify = !stopped
                stopped = true
                closeWeb()
                releaseAudio()
                if (notify) onEnd(message)
            }
        }
    }

    private fun closeWeb() {
        val server = web ?: return
        web = null
        server.stop()
    }

    fun stop() {
        stopped = true
        socket?.close()
    }

    private fun listen(udp: DatagramSocket) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val filter = Vban.Filter(code)
        val bytes = ByteArray(Vban.MAX_BYTES + 1)
        val packet = DatagramPacket(bytes, bytes.size)
        while (!stopped) {
            val idle = SystemClock.elapsedRealtime() - last
            if (idle >= 120000 && !allowCertificate &&
                SystemClock.elapsedRealtime() - waitingSince >= 120000) break
            if (idle >= 600 && receiving) releaseIfIdle()
            packet.length = bytes.size
            try {
                udp.receive(packet)
            } catch (_: SocketTimeoutException) {
                continue
            }
            if (filter.accept(bytes, packet.length, packet.address, SystemClock.elapsedRealtime())) {
                play("udp", null, filter.rate, filter.channels, bytes, Vban.HEADER, packet.length)
            }
        }
    }

    @Synchronized private fun releaseIfIdle() {
        if (SystemClock.elapsedRealtime() - last >= 600) releaseAudio()
    }

    @Synchronized private fun releaseAudio() {
        output?.release()
        output = null
        receiving = false
        applied = -1
        sequence = -1
        owner = ""
    }

    /** HTTPS and VBAN share a single output. Drop stale frames and never mix two microphones. */
    @Synchronized private fun play(source: String, seq: Long?, rate: Int, channels: Int,
                                  data: ByteArray, start: Int, end: Int): Boolean {
        if (stopped) return false
        val now = SystemClock.elapsedRealtime()
        if (now - last >= 600) releaseAudio()
        if (owner.isNotEmpty() && owner != source) return false
        if (seq != null && seq <= sequence) return true
        owner = source
        if (seq != null) sequence = seq
        val track = output ?: openTrack(rate, channels).also { output = it }
        val level = volume.coerceIn(0, 100)
        if (level != applied) {
            val gain = level / 100f
            @Suppress("DEPRECATION")
            track.setStereoVolume(gain, gain)
            applied = level
        }
        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
        var offset = start
        while (!stopped && offset < end) {
            val written = track.write(data, offset, end - offset)
            check(written > 0)
            offset += written
        }
        last = SystemClock.elapsedRealtime()
        receiving = !stopped
        return receiving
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
