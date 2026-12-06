package io.github.deepyc.onboard.frame;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EndianTest {

    @Test
    void twoByteEndians() {
        assertArrayEquals(new Endian[]{Endian.AB, Endian.BA}, Endian.forWidth(2));
    }

    @Test
    void fourByteEndians() {
        assertEquals(4, Endian.forWidth(4).length);
    }

    @Test
    void rejectsUnsupportedWidth() {
        assertThrows(IllegalArgumentException.class, () -> Endian.forWidth(3));
    }
}
