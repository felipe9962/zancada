package app.zancada.treadmill.usb

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadPacketsTest {
    private val rests = mutableListOf<Long>()
    private val packets = mutableListOf<ByteArray>()

    @Test
    fun `a read that fails rests before the next one rather than spinning`() {
        // A dead connection fails every read at once, which kept a core busy until the close.
        var reads = 0

        readPackets(isOpen = { reads < 3 }, read = { reads++; -1 }, onPacket = { packets += it }, rest = { rests += it })

        assertEquals(3, rests.size)
        assertTrue(rests.all { it > 0 })
        assertTrue(packets.isEmpty())
    }

    @Test
    fun `packets are handed on as they come, with no rest in between`() {
        val frames = ArrayDeque(listOf(byteArrayOf(2, 0x13, 1, 2), byteArrayOf(2, 0x15, 6, 102, 0, 0, 0, 0x40, 0x40)))

        readPackets(
            isOpen = { frames.isNotEmpty() },
            read = { buffer -> frames.removeFirst().also { it.copyInto(buffer) }.size },
            onPacket = { packets += it },
            rest = { rests += it },
        )

        assertEquals(2, packets.size)
        assertArrayEquals(byteArrayOf(2, 0x13, 1, 2), packets[0])
        assertTrue(rests.isEmpty())
    }

    @Test
    fun `an empty or zeroed packet is not handed on`() {
        val frames = ArrayDeque(listOf(byteArrayOf(0, 0, 0), byteArrayOf(2)))

        readPackets(
            isOpen = { frames.isNotEmpty() },
            read = { buffer -> frames.removeFirst().also { it.copyInto(buffer) }.size },
            onPacket = { packets += it },
            rest = { rests += it },
        )

        assertTrue(packets.isEmpty())
    }
}
