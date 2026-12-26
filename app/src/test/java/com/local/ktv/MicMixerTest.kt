package com.local.ktv

import com.local.phoneaudio.Vban
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MicMixerTest {
    private val mixer = MicMixer("123456")
    private val ip = Vban.privateAddress("192.168.1.50")!!
    private val out = ShortArray(MicMixer.BLOCK)

    private fun pcm(value: Int) = ByteBuffer.allocate(960).order(ByteOrder.LITTLE_ENDIAN).apply {
        repeat(480) { putShort(value.toShort()) }
    }.array()

    private fun udpPacket(value: Int): ByteArray {
        val data = Vban.newPacket("123456")
        pcm(value).copyInto(data, Vban.HEADER, 0, 480)
        return data
    }

    @Test fun twoPhonesContributeToTheSameBlock() {
        assertEquals(1, mixer.web("a", 1, pcm(8000), 0))
        assertEquals(2, mixer.web("b", 1, pcm(-2000), 3))
        assertTrue(mixer.render(out, 5))
        assertTrue(out.all { it.toInt() == 4242 })
        assertTrue(mixer.render(out, 15))
        assertTrue(out.all { it.toInt() == 4242 })
        assertTrue(mixer.render(out, 25))
        assertTrue(out.all { it.toInt() == 0 })
    }

    @Test fun fourPhonesClipSafelyAndFifthCanJoinAfterTimeout() {
        for (n in 1..4) assertEquals(n, mixer.web("$n", 1, pcm(32000), n * 10L))
        assertEquals(0, mixer.web("full", 1, pcm(-32000), 50))
        assertTrue(mixer.render(out, 50))
        assertTrue(out.all { it == Short.MAX_VALUE })
        assertEquals(4, mixer.web("full", 2, pcm(-32000), 810))
        assertEquals(4, mixer.activeCount)
        assertFalse(mixer.render(out, 1610))
        assertEquals(0, mixer.activeCount)
    }

    @Test fun duplicateAndLateFramesDoNotExtendTheSession() {
        mixer.web("a", 5, pcm(-7000), 0)
        mixer.web("a", 5, pcm(3000), 150)
        mixer.web("a", 4, pcm(3000), 200)
        mixer.render(out, 200)
        assertTrue(out.all { it.toInt() == -7000 })
        mixer.render(out, 210)
        mixer.render(out, 220)
        assertTrue(out.all { it.toInt() == 0 })
        assertFalse(mixer.render(out, 800))
        assertEquals(1, mixer.web("a", 0, pcm(321), 801))
        mixer.render(out, 802)
        assertTrue(out.all { it.toInt() == 321 })
    }

    @Test fun staleBurstIsBoundedToSixtyMilliseconds() {
        for (n in 1..10) mixer.web("a", n.toLong(), pcm(n), 0)
        for (n in 8..10) repeat(2) {
            mixer.render(out, 3)
            assertTrue(out.all { it.toInt() == n })
        }
    }

    @Test fun independentUdpPortsAndWebMixAtTheSameRate() {
        val a = udpPacket(5000)
        val b = udpPacket(-2000)
        val bad = Vban.newPacket("654321")
        assertFalse(mixer.udp(ip, 4, bad, bad.size, 0))
        assertEquals(0, mixer.activeCount)
        assertTrue(mixer.udp(ip, 1, a, a.size, 0))
        assertFalse(mixer.udp(ip, 1, a, a.size, 1))
        assertTrue(mixer.udp(ip, 2, b, b.size, 1))
        assertEquals(3, mixer.web("a", 1, pcm(1000), 1))
        mixer.render(out, 5)
        assertTrue(out.take(120).all { it.toInt() == 2309 })
        assertTrue(out.drop(120).all { it.toInt() == 577 })
    }

    @Test fun stereo44100PreservesFractionAcrossDatagrams() {
        val data = Vban.newPacket("123456").copyOf(Vban.HEADER + 147 * 4)
        data[4] = 16
        data[5] = 146.toByte()
        data[6] = 1
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(Vban.HEADER)
        repeat(147) { buffer.putShort(-4000).putShort(2000) }
        repeat(3) {
            Vban.sequence(data, it)
            assertTrue(mixer.udp(ip, 12, data, data.size, it.toLong()))
        }
        mixer.render(out, 10)
        assertTrue(out.all { it.toInt() == -1000 })
    }
}
