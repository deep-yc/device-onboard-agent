package io.github.deepyc.onboard.model;

import io.github.deepyc.onboard.frame.Bytes;
import io.github.deepyc.onboard.frame.Endian;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RawTypeTest {

    @Test
    void typesByWidth() {
        assertArrayEquals(new RawType[]{RawType.U16, RawType.S16}, RawType.ofWidth(2));
        assertArrayEquals(new RawType[]{RawType.U32, RawType.S32, RawType.F32}, RawType.ofWidth(4));
        assertThrows(IllegalArgumentException.class, () -> RawType.ofWidth(3));
    }

    @Test
    void decodeDelegatesToBytes() {
        byte[] one = Bytes.bigEndian32(1L);
        byte[] minusOne = Bytes.bigEndian32(0xFFFFFFFFL);
        byte[] f15 = Bytes.bigEndian32(Float.floatToIntBits(1.5f));

        assertEquals(1L, RawType.U32.decode(one, 0, Endian.ABCD));
        assertEquals(-1, RawType.S32.decode(minusOne, 0, Endian.ABCD));
        assertEquals(1.5, RawType.F32.decode(f15, 0, Endian.ABCD), 1e-6);
    }
}
