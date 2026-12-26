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
    private val mixer = MicMixer(code)
    val activeCount get() = mixer.activeCount
    private val audioReady = java.util.concurrent.Semaphore(0)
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
    fun start(context: android.content.Context, onEnd: (String) -> Unit) {
        waitingSince = SystemClock.elapsedRealtime()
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
                    if (stopped) 0 else mixer.web(peer, seq, pcm, SystemClock.elapsedRealtime()).also {
                        if (it > 0) wakePlayer()
                    }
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
                    udp.receiveBufferSize = 32768
                    thread(name = "KTV voice mix") {
                        try {
                            playMix()
                        } catch (_: Exception) {
                            // End the session through the receiver's normal error path.
                            udp.close()
                        }
                    }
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
                audioReady.release()
                closeWeb()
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

    private fun wakePlayer() {
        if (audioReady.availablePermits() == 0) audioReady.release()
    }

    private fun listen(udp: DatagramSocket) {
        val bytes = ByteArray(Vban.MAX_BYTES + 1)
        val packet = DatagramPacket(bytes, bytes.size)
        while (!stopped) {
            val last = maxOf(mixer.lastAudio, waitingSince)
            if (!allowCertificate && SystemClock.elapsedRealtime() - last >= 120000) break
            packet.length = bytes.size
            try {
                udp.receive(packet)
            } catch (_: SocketTimeoutException) {
                continue
            }
            if (mixer.udp(packet.address, packet.port, bytes, packet.length, SystemClock.elapsedRealtime())) {
                wakePlayer()
            }
        }
    }

    /** Only this thread owns AudioTrack. Blocking writes pace the mixer independently of network I/O. */
    @Suppress("DEPRECATION")
    private fun playMix() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val samples = ShortArray(MicMixer.BLOCK)
        while (!stopped) {
            audioReady.acquire()
            if (stopped || mixer.activeCount == 0) continue
            val mask = AudioFormat.CHANNEL_OUT_MONO
            val format = AudioFormat.ENCODING_PCM_16BIT
            val minimum = AudioTrack.getMinBufferSize(MicMixer.RATE, mask, format)
            check(minimum > 0)
            val track = AudioTrack(AudioManager.STREAM_MUSIC, MicMixer.RATE, mask, format,
                maxOf(minimum, MicMixer.BLOCK * 4), AudioTrack.MODE_STREAM)
            try {
                var applied = -1
                track.play()
                while (!stopped && mixer.render(samples, SystemClock.elapsedRealtime())) {
                    val level = volume.coerceIn(0, 100)
                    if (level != applied) {
                        val gain = level / 100f
                        track.setStereoVolume(gain, gain)
                        applied = level
                    }
                    var offset = 0
                    while (!stopped && offset < samples.size) {
                        val written = track.write(samples, offset, samples.size - offset)
                        check(written > 0)
                        offset += written
                    }
                }
            } finally {
                track.release()
            }
        }
    }
}
