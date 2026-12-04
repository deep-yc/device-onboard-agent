package io.github.deepyc.onboard.model;

/** 闭区间 [start, end]。 */
public record Range(int start, int end) implements Comparable<Range> {

    public Range {
        if (end < start) {
            throw new IllegalArgumentException("end < start: " + start + ".." + end);
        }
    }

    public static Range of(int start, int end) {
        return new Range(start, end);
    }

    public int length() {
        return end - start + 1;
    }

    @Override
    public int compareTo(Range o) {
        return Integer.compare(start, o.start);
    }

    @Override
    public String toString() {
        return "[" + start + ", " + end + "]";
    }
}
