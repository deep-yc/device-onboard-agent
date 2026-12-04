package io.github.deepyc.onboard.engine;

import io.github.deepyc.onboard.frame.ModbusFrame;
import io.github.deepyc.onboard.frame.ReadCoils;
import io.github.deepyc.onboard.frame.ReadDiscreteInputs;
import io.github.deepyc.onboard.frame.ReadHoldingRegisters;
import io.github.deepyc.onboard.frame.ReadInputRegisters;
import io.github.deepyc.onboard.frame.Response;
import io.github.deepyc.onboard.model.Budget;
import io.github.deepyc.onboard.model.Point;
import io.github.deepyc.onboard.model.Range;
import io.github.deepyc.onboard.transport.ModbusTransport;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 一次探测的全部上下文：已完成的事实 + 预算 + 审计。 */
public final class ProbeCtx {

    private final ModbusTransport transport;
    private final Budget budget;
    private final List<String> audit = new ArrayList<>();

    private int unit = -1;
    private final Set<Integer> supportedFcs = new LinkedHashSet<>();
    private final Map<Integer, List<Range>> ranges = new LinkedHashMap<>();
    private final Map<String, byte[]> raw = new LinkedHashMap<>();
    private final List<Point> points = new ArrayList<>();
    private String template = "UNRECOGNIZED";
    private String status = "UNRECOGNIZED";
    private double confidence = 0;

    public ProbeCtx(ModbusTransport transport, Budget budget) {
        this.transport = transport;
        this.budget = budget;
    }

    public Response read(int fc, int addr, int qty) {
        ModbusFrame frame = switch (fc) {
            case 1 -> new ReadCoils(unit, addr, qty);
            case 2 -> new ReadDiscreteInputs(unit, addr, qty);
            case 3 -> new ReadHoldingRegisters(unit, addr, qty);
            case 4 -> new ReadInputRegisters(unit, addr, qty);
            default -> throw new IllegalArgumentException("fc=" + fc);
        };
        budget.consumeFrame();
        Response r = transport.exchange(frame);
        audit.add(String.format("fc%d u%d a%d q%d -> %s", fc, unit, addr, qty,
                r.ok() ? "OK " + r.data().length + "B" : r.exceptionName()));
        return r;
    }

    public Response readUnit(int probeUnit, int fc, int addr, int qty) {
        int saved = unit;
        unit = probeUnit;
        try {
            return read(fc, addr, qty);
        } finally {
            unit = saved;
        }
    }

    public String cacheKey(int fc, int addr) {
        return fc + ":" + addr;
    }

    public void putRaw(int fc, int addr, byte[] data) {
        raw.put(cacheKey(fc, addr), data);
    }

    public byte[] raw(int fc, int addr) {
        return raw.get(cacheKey(fc, addr));
    }

    public void addRange(int fc, Range r) {
        ranges.computeIfAbsent(fc, k -> new ArrayList<>()).add(r);
    }

    public void setRanges(int fc, List<Range> list) {
        ranges.put(fc, list);
    }

    public void mergeRanges() {
        ranges.replaceAll((fc, list) -> {
            List<Range> sorted = new ArrayList<>(list);
            sorted.sort(Range::compareTo);
            List<Range> merged = new ArrayList<>();
            for (Range r : sorted) {
                if (merged.isEmpty()) {
                    merged.add(r);
                    continue;
                }
                Range last = merged.get(merged.size() - 1);
                if (r.start() <= last.end() + 1) {
                    merged.set(merged.size() - 1, new Range(last.start(), Math.max(last.end(), r.end())));
                } else {
                    merged.add(r);
                }
            }
            return merged;
        });
    }

    public ModbusTransport transport() {
        return transport;
    }

    public Budget budget() {
        return budget;
    }

    public List<String> audit() {
        return audit;
    }

    public int unit() {
        return unit;
    }

    public void unit(int u) {
        this.unit = u;
    }

    public Set<Integer> supportedFcs() {
        return supportedFcs;
    }

    public Map<Integer, List<Range>> ranges() {
        return ranges;
    }

    public List<Point> points() {
        return points;
    }

    public String template() {
        return template;
    }

    public void template(String t) {
        this.template = t;
    }

    public String status() {
        return status;
    }

    public void status(String s) {
        this.status = s;
    }

    public double confidence() {
        return confidence;
    }

    public void confidence(double c) {
        this.confidence = c;
    }
}
