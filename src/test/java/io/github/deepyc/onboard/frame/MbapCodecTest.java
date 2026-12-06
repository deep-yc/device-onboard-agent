package io.github.deepyc.onboard.frame;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class MbapCodecTest {

    @Test
    void encodeReadRequest() {
        byte[] b = MbapCodec.encode(0x1234, new ReadHoldingRegisters(7, 0x2000, 2));

        assertArrayEquals(new byte[]{0x12, 0x34, 0, 0, 0, 6, 7, 3, 0x20, 0, 0, 2}, b);
    }

    @Test
    void readNormalResponse() throws Exception {
        // MBAP 头(6) + unit(1) + fc(1) + byteCount(1) + data(2)
        byte[] raw = {0, 1, 0, 0, 0, 5, 1, 3, 2, 0, 10};

        Response r = MbapCodec.read(new ByteArrayInputStream(raw));

        assertTrue(r.ok());
        assertEquals(1, r.unit());
        assertEquals(3, r.fc());
        assertArrayEquals(new byte[]{0, 10}, r.data());
        assertEquals("00 0A", r.hex());
    }

    @Test
    void readExceptionResponse() throws Exception {
        byte[] raw = {0, 1, 0, 0, 0, 3, 1, (byte) 0x83, 2};

        Response r = MbapCodec.read(new ByteArrayInputStream(raw));

        assertFalse(r.ok());
        assertEquals(3, r.fc(), "异常响应应去掉 0x80 位");
        assertEquals(2, r.exceptionCode());
        assertEquals("ILLEGAL_DATA_ADDRESS", r.exceptionName());
    }

    @Test
    void readRejectsIllegalLength() {
        byte[] raw = {0, 1, 0, 0, 0, 1};

        assertThrows(IOException.class, () -> MbapCodec.read(new ByteArrayInputStream(raw)));
    }

    @Test
    void frameConstructorValidatesRanges() {
        assertThrows(IllegalArgumentException.class, () -> new ReadHoldingRegisters(0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new ReadHoldingRegisters(1, 0, 126));
        assertThrows(IllegalArgumentException.class, () -> new ReadHoldingRegisters(1, 65536, 1));
    }
}
