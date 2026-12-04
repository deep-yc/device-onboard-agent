package io.github.deepyc.onboard.model;

import java.util.List;

/** 一次探测的最终产物。 */
public record ProbeResult(
        String status,
        String template,
        int unit,
        List<Point> points,
        int frames,
        long elapsedMs,
        double confidence,
        List<String> audit
) {

    public PointTable pointTable() {
        return new PointTable(points);
    }

    public String brief() {
        return String.format("%-8s u%-3d %-16s %2d 点  %3d 帧  %4dms  conf=%.2f",
                status, unit, template, points.size(), frames, elapsedMs, confidence);
    }
}
