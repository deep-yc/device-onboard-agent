package io.github.deepyc.onboard.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RangeTest {

    @Test
    void lengthIsInclusive() {
        assertEquals(1, new Range(10, 10).length());
        assertEquals(11, new Range(0, 10).length());
    }

    @Test
    void rejectsInvertedRange() {
        assertThrows(IllegalArgumentException.class, () -> new Range(5, 4));
    }

    @Test
    void comparesByStart() {
        assertTrue(new Range(1, 9).compareTo(new Range(2, 2)) < 0);
        assertEquals(0, new Range(3, 4).compareTo(new Range(3, 99)));
    }

    @Test
    void ofFactoryMatchesConstructor() {
        assertEquals(new Range(7, 8), Range.of(7, 8));
    }
}
