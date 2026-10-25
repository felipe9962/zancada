package app.zancada.treadmill.fitpro

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FitProTest {
    @Test
    fun `write encodes the feature and value little endian`() {
        assertArrayEquals(hex("02 02 06 5A 02 00 00 A0 40 00"), FitPro.write(Feature.WORKOUT_STATE, BoardPhase.PAUSED.code.toFloat()))
        assertArrayEquals(hex("02 02 06 5A 02 00 00 40 40 00"), FitPro.write(Feature.WORKOUT_STATE, 3f))
        assertArrayEquals(hex("02 02 06 91 01 00 00 80 3F 00"), FitPro.write(Feature.TARGET_GRADE, 1f))
    }

    @Test
    fun `the pause frame is the one tested on the belt`() {
        assertArrayEquals(hex("02 02 06 5A 02 00 00 A0 40 00"), FitPro.pause())
    }

    @Test
    fun `subscribe lists up to eight ids and ends with a zero`() {
        assertArrayEquals(hex("02 01 04 66 00 5A 02 00"), FitPro.subscribe(listOf(102, 602)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `subscribe refuses more than eight ids`() {
        FitPro.subscribe((1..9).toList())
    }

    @Test
    fun `the setup requests match the protocol notes`() {
        assertArrayEquals(hex("02 07 00 00"), FitPro.unsubscribeAll())
        assertArrayEquals(hex("02 06 00"), FitPro.supportedFeatures())
        assertArrayEquals(hex("02 0E 01 02 00"), FitPro.productInfo())
    }

    @Test
    fun `parses an event`() {
        assertEquals(Frame.Event(Feature.WORKOUT_STATE, 5f), FitPro.parse(hex("02 15 06 5A 02 00 00 A0 40")))
    }

    @Test
    fun `parses an ack with the confirmed request type`() {
        assertEquals(Frame.Ack(RequestType.WRITE), FitPro.parse(hex("02 13 01 02")))
    }

    @Test
    fun `parses an error with the failed request type and code`() {
        assertEquals(Frame.Error(RequestType.WRITE, 7), FitPro.parse(hex("02 14 02 02 07")))
    }

    @Test
    fun `parses a feature list and its empty end marker`() {
        assertEquals(Frame.Features(listOf(10, 102)), FitPro.parse(hex("02 11 04 0A 00 66 00")))
        assertEquals(Frame.Features(emptyList()), FitPro.parse(hex("02 11 00")))
    }

    @Test
    fun `ignores frames from other channels`() {
        assertNull(FitPro.parse(hex("05 15 06 5A 02 00 00 A0 40")))
    }

    @Test
    fun `a packet splits into frames by their length byte`() {
        val reader = PacketReader()
        val frames = reader.read(hex("02 13 01 02 02 15 06 2D 01 00 00 C0 3F 00 00 00"))
        assertEquals(listOf(Frame.Ack(RequestType.WRITE), Frame.Event(Feature.TARGET_KPH, 1.5f)), frames)
    }

    @Test
    fun `a repeated packet is dropped`() {
        val reader = PacketReader()
        val packet = hex("02 15 06 5C 02 00 00 80 3F")
        assertEquals(1, reader.read(packet).size)
        assertEquals(0, reader.read(packet.copyOf()).size)
        assertEquals(1, reader.read(hex("02 15 06 5C 02 00 00 00 40")).size)
    }

    @Test
    fun `a truncated frame is not parsed`() {
        assertEquals(emptyList<Frame>(), PacketReader().read(hex("02 15 06 5A 02")))
    }

    private fun hex(text: String): ByteArray = text.split(" ").map { it.toInt(16).toByte() }.toByteArray()
}
