package com.local.ktv

import com.local.phoneaudio.Vban
import java.net.InetAddress
import org.junit.Assert.*
import org.junit.Test

class VbanTest {
    private val source = Vban.privateAddress("192.168.0.9")!!
    private val filter = Vban.Filter("123456")
    private val packet = Vban.newPacket("123456")

    @Test fun onlyPrivateNumericAddresses() {
        for (ip in listOf("localhost", "127.0.0.1", "8.8.8.8", "172.32.0.1", "10.0.1.256", "192.168.01.1"))
            assertNull(Vban.privateAddress(ip))
        assertNotNull(Vban.privateAddress("172.31.255.1"))
        assertNotNull(Vban.privateAddress("10.0.0.1"))
        assertFalse(filter.accept(packet, packet.size, InetAddress.getByName("8.8.8.8"), 0))
    }

    @Test fun androidPacketHasExpectedWireFormat() {
        assertEquals(508, packet.size)
        assertEquals("VBAN", String(packet, 0, 4))
        assertArrayEquals(byteArrayOf(3, -17, 0, 1), packet.copyOfRange(4, 8))
        assertEquals("123456", String(packet, 8, 6))
        Vban.sequence(packet, 0x12345678)
        assertArrayEquals(byteArrayOf(0x78, 0x56, 0x34, 0x12), packet.copyOfRange(24, 28))
        assertTrue(filter.accept(packet, packet.size, source, 0))
        assertEquals(48000, filter.rate)
        assertEquals(1, filter.channels)
    }

    @Test fun acceptsIndependentStereoFixtureWith256Frames() {
        val raw = ByteArray(1052)
        "VBAN".toByteArray().copyInto(raw)
        byteArrayOf(16, -1, 1, 1).copyInto(raw, 4)
        "123456".toByteArray().copyInto(raw, 8)
        assertTrue(filter.accept(raw, raw.size, source, 0))
        assertEquals(44100, filter.rate)
        assertEquals(2, filter.channels)
    }

    @Test fun rejectsOtherNamesTruncationAndNonPcm() {
        for (i in listOf(0, 4, 5, 6, 7, 8, 14)) {
            val bad = packet.clone()
            bad[i] = 70
            assertFalse(filter.accept(bad, bad.size, source, 0))
        }
        for (size in listOf(-1, 0, 27, 28, 507, 509, 1053))
            assertFalse(filter.accept(packet, size, source, 0))
        assertTrue(filter.accept(packet, packet.size, source, 0))
    }

    @Test fun filtersDuplicatesAndCompetingPhonesAndAllowsRestart() {
        fun send(seq: Int, time: Long, ip: InetAddress = source): Boolean {
            Vban.sequence(packet, seq)
            return filter.accept(packet, packet.size, ip, time)
        }
        val other = Vban.privateAddress("192.168.0.10")!!
        assertTrue(send(-2, 0))
        assertTrue(send(-1, 5))
        assertTrue(send(0, 10))
        assertFalse(send(0, 15))
        assertTrue(send(3, 20))
        assertFalse(send(2, 25))
        assertFalse(send(4, 30, other))
        assertTrue(send(0, 1300, other))
    }
}
