package com.local.maidongmic

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Process
import android.text.InputFilter
import android.text.InputType
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.local.phoneaudio.Vban
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

class MicActivity : Activity() {
    private lateinit var host: EditText
    private lateinit var code: EditText
    private lateinit var toggle: Button
    private lateinit var status: TextView
    @Volatile private var worker: Thread? = null
    private var pending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun label(title: String, size: Float, color: Int = Color.WHITE) =
            TextView(this).apply {
                text = title
                textSize = size
                setTextColor(color)
                setPadding(0, pad / 2, 0, pad / 2)
                form.addView(this, -1, -2)
            }
        val gold = Color.rgb(255, 209, 110)
        label("麦动话筒", 30f, gold)
        label("电视打开「扫码点歌 → 手机话筒」，连接同一个家庭网络。", 16f)
        host = EditText(this).apply {
            hint = "电视 IP，例如 192.168.1.8"
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.")
            filters = arrayOf(InputFilter.LengthFilter(15))
            setSingleLine()
            setText(getPreferences(0).getString("host", ""))
            form.addView(this, -1, -2)
        }
        code = EditText(this).apply {
            hint = "电视上的 6 位话筒码"
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(6))
            setSingleLine()
            form.addView(this, -1, -2)
        }
        status = label("请先调低电视音量，远离扬声器。", 15f, gold)
        toggle = Button(this).apply {
            text = "开始传声"
            textSize = 19f
            setOnClickListener { if (worker == null) startMic() else stopMic("已停止传声") }
            form.addView(this, -1, -2)
        }
        label("仅在前台传声。锁屏、切换应用或按停止即关麦。音频通过局域网明文传输，不保存录音，请只在可信网络使用。", 14f, Color.LTGRAY)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.rgb(25, 17, 46))
            addView(form, -1, -2)
            fitsSystemWindows = true
        })
    }

    private fun startMic() {
        val ip = Vban.privateAddress(host.text.toString().trim())
        val stream = code.text.toString()
        if (ip == null || !stream.matches(Regex("[0-9]{6}"))) {
            status.text = "请检查电视的局域网 IP 和 6 位话筒码"
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pending = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        getPreferences(0).edit().putString("host", ip.hostAddress).apply()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        status.text = "正在启动麦克风…"
        toggle.text = "停止传声"
        host.isEnabled = false
        code.isEnabled = false
        worker = thread(start = false, name = "KTV microphone") {
            val current = Thread.currentThread()
            try {
                transmit(ip, stream)
            } catch (_: Exception) {
                runOnUiThread {
                    if (worker === current) stopMic("传声失败，请检查麦克风占用和 Wi-Fi 连接")
                }
            }
        }
        worker?.start()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode != 1 || !pending) return
        pending = false
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) startMic()
        else status.text = "请在手机设置中允许麦动话筒使用麦克风"
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun transmit(ip: InetAddress, stream: String) {
        val current = Thread.currentThread()
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val mono = AudioFormat.CHANNEL_IN_MONO
        val pcm = AudioFormat.ENCODING_PCM_16BIT
        val min = AudioRecord.getMinBufferSize(48000, mono, pcm)
        check(min > 0)
        val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
            48000, mono, pcm, maxOf(min, Vban.FRAMES * 8))
        try {
            DatagramSocket().use { udp ->
                val bytes = Vban.newPacket(stream)
                val packet = DatagramPacket(bytes, bytes.size, ip, Vban.PORT)
                var seq = 0
                if (worker !== current) return
                recorder.startRecording()
                check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                while (worker === current) {
                    var offset = Vban.HEADER
                    while (offset < bytes.size && worker === current) {
                        val count = recorder.read(bytes, offset, bytes.size - offset)
                        check(count > 0)
                        offset += count
                    }
                    if (worker !== current) break
                    Vban.sequence(bytes, seq++)
                    udp.send(packet)
                    if (seq == 1) runOnUiThread {
                        if (worker === current) status.text = "正在发送，请在电视确认「已收到声音」"
                    }
                }
            }
        } finally {
            recorder.release()
        }
    }

    private fun stopMic(message: String) {
        worker = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        host.isEnabled = true
        code.isEnabled = true
        toggle.text = "开始传声"
        status.text = message
    }

    override fun onPause() {
        if (worker != null) stopMic("已暂停，请点击开始传声")
        super.onPause()
    }

    override fun onStop() {
        pending = false
        if (worker != null) stopMic("已停止传声")
        super.onStop()
    }
}
