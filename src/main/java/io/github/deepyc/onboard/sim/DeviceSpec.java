package io.github.deepyc.onboard.sim;

import io.github.deepyc.onboard.frame.Bytes;
import io.github.deepyc.onboard.frame.Endian;
import io.github.deepyc.onboard.model.Range;
import io.github.deepyc.onboard.model.RawType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一台模拟设备的寄存器布局描述。
 *
 * <p>设备按自己的「线序」编码，Agent 必须靠探测反推出类型/字节序/系数，
 * 这正是本项目的题目。</p>
 */
public final class DeviceSpec {

    /** 一个寄存器点。 */
    public record Reg(int fc, int addr, RawType type, Endian endian, double scale,
                      String code, String unit, double base, double amp, double periodMs) {

        int regs() {
            return (int) Math.ceil(type.width() / 2.0);
        }

        double physical(long tick) {
            double phase = 2 * Math.PI * (tick % (long) periodMs) / periodMs;
            return base + amp * Math.sin(phase);
        }
    }

    /** 一个位点。 */
    public record Coil(int fc, int addr, String code, java.util.function.LongPredicate on) {
    }

    private final String name;
    private final int unit;
    private final Map<Integer, List<Range>> valid = new LinkedHashMap<>();
    private final Map<Integer, List<Range>> zero = new LinkedHashMap<>();
    private final List<Reg> regs = new ArrayList<>();
    private final List<Coil> coils = new ArrayList<>();

    public DeviceSpec(String name, int unit) {
        this.name = name;
        this.unit = unit;
    }

    public DeviceSpec valid(int fc, int from, int to) {
        valid.computeIfAbsent(fc, k -> new ArrayList<>()).add(Range.of(from, to));
        return this;
    }

    public DeviceSpec zeroRange(int fc, int from, int to) {
        zero.computeIfAbsent(fc, k -> new ArrayList<>()).add(Range.of(from, to));
        return this;
    }

    public DeviceSpec reg(int fc, int addr, RawType type, Endian endian, double scale,
                          String code, String unit, double base, double amp, double periodMs) {
        regs.add(new Reg(fc, addr, type, endian, scale, code, unit, base, amp, periodMs));
        return this;
    }

    public DeviceSpec coil(int fc, int addr, String code, java.util.function.LongPredicate on) {
        coils.add(new Coil(fc, addr, code, on));
        return this;
    }

    public String name() {
        return name;
    }

    public int unit() {
        return unit;
    }

    public List<Reg> regs() {
        return regs;
    }

    public List<Coil> coils() {
        return coils;
    }

    public List<Range> validRanges(int fc) {
        return valid.getOrDefault(fc, List.of());
    }

    public boolean supports(int fc) {
        return valid.containsKey(fc);
    }

    /** 返回寄存器区字节，null 表示该请求应回异常。 */
    public byte[] buildRegisters(int fc, int addr, int qty, long tick) {
        List<Range> ranges = valid.get(fc);
        if (ranges == null) {
            return null;
        }
        for (int a = addr; a < addr + qty; a++) {
            if (!contains(ranges, a)) {
                return null;
            }
        }
        byte[] out = new byte[qty * 2];
        if (contains(zero.getOrDefault(fc, List.of()), addr, addr + qty)) {
            return out;
        }
        for (Reg r : regs) {
            if (r.fc() != fc) {
                continue;
            }
            if (r.addr() < addr || r.addr() + r.regs() > addr + qty) {
                continue;
            }
            writeReg(out, (r.addr() - addr) * 2, r, tick);
        }
        return out;
    }

    /** 返回位区字节（LSB 优先），null 表示异常。 */
    public byte[] buildBits(int fc, int addr, int qty, long tick) {
        List<Range> ranges = valid.get(fc);
        if (ranges == null) {
            return null;
        }
        for (int a = addr; a < addr + qty; a++) {
            if (!contains(ranges, a)) {
                return null;
            }
        }
        byte[] out = new byte[(qty + 7) / 8];
        for (Coil c : coils) {
            if (c.fc() != fc || c.addr() < addr || c.addr() >= addr + qty) {
                continue;
            }
            if (c.on().test(tick)) {
                int bit = c.addr() - addr;
                out[bit / 8] |= (byte) (1 << (bit % 8));
            }
        }
        return out;
    }

    private static void writeReg(byte[] out, int pos, Reg r, long tick) {
        double v = r.physical(tick) / r.scale();
        byte[] be;
        switch (r.type()) {
            case U16, S16 -> be = Bytes.bigEndian16((long) Math.round(v) & 0xFFFF);
            case U32, S32 -> be = Bytes.bigEndian32((long) Math.round(v) & 0xFFFFFFFFL);
            case F32 -> be = Bytes.bigEndian32(Float.floatToIntBits((float) v) & 0xFFFFFFFFL);
            default -> throw new IllegalStateException();
        }
        Bytes.writeBigEndian(be, out, pos, r.endian());
    }

    private static boolean contains(List<Range> ranges, int a) {
        for (Range r : ranges) {
            if (a >= r.start() && a <= r.end()) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(List<Range> ranges, int from, int to) {
        for (Range r : ranges) {
            if (from >= r.start() && to - 1 <= r.end()) {
                return true;
            }
        }
        return false;
    }
}
