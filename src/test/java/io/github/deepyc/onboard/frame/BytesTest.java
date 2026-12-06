package io.github.deepyc.onboard.frame;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BytesTest {

    @Test
    void u16DecodesBothEndians() {
        byte[] ab = {0x12, 0x34};
        byte[] ba = {0x34, 0x12};

        assertEquals(0x1234, Bytes.u16(ab, 0, Endian.AB));
        assertEquals(0x1234, Bytes.u16(ba, 0, Endian.BA));
    }

    @Test
    void s16HandlesNegative() {
        byte[] minusTwo = {(byte) 0xFF, (byte) 0xFE};

        assertEquals(-2, Bytes.s16(minusTwo, 0, Endian.AB));
    }

    @Test
    void f32DecodesBothEndians() {
        float v = 230.5f;
        byte[] be = Bytes.bigEndian32(Float.floatToIntBits(v));
        byte[] le = {be[3], be[2], be[1], be[0]};

        assertEquals(v, Bytes.f32(be, 0, Endian.ABCD), 1e-6);
        assertEquals(v, Bytes.f32(le, 0, Endian.DCBA), 1e-6);
    }

    @Test
    void wordSwapRoundTrips() {
        byte[] be = {0x3F, (byte) 0x80, 0, 0};
        byte[] wire = new byte[4];

        Bytes.writeBigEndian(be, wire, 0, Endian.CDAB);

        assertArrayEquals(new byte[]{0, 0, 0x3F, (byte) 0x80}, wire);
        assertArrayEquals(be, Bytes.toBigEndian(wire, 0, Endian.CDAB));
    }
}
