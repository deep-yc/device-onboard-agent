package io.github.deepyc.onboard.engine;

import io.github.deepyc.onboard.frame.Endian;
import io.github.deepyc.onboard.model.Point;
import io.github.deepyc.onboard.model.RawType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 设备族识别与语义命名。
 *
 * <p>签名规则是确定性的：先用值域与布局判族，再按族内偏移命名。
 * 认不出的就返回 UNRECOGNIZED——工业场景里"说不知道"比"编一个"安全。</p>
 */
public final class Tagger {

    public record Tagged(String template, List<Point> points, double confidence) {
    }

    public Tagged tag(List<Point> raw, Map<Integer, Double> values) {
        if (raw.isEmpty()) {
            return new Tagged("UNRECOGNIZED", raw, 0);
        }
        boolean hasBits = raw.stream().anyMatch(p -> p.fc() == 1 || p.fc() == 2);
        List<Point> registers = raw.stream().filter(p -> p.fc() == 3 || p.fc() == 4).toList();
        boolean onlyFc4 = !registers.isEmpty() && registers.stream().allMatch(p -> p.fc() == 4);

        if (hasBits && !registers.isEmpty()) {
            return new Tagged("温控器", nameThermostat(raw), 0.8);
        }
        if (onlyFc4) {
            int minAddr = registers.stream().mapToInt(Point::addr).min().orElse(0);
            if (minAddr >= 1000) {
                return new Tagged("光伏逆变器", nameInverter(registers), 0.8);
            }
            return new Tagged("输入寄存器传感器", nameSensor(registers), 0.7);
        }
        if (looksLikeInverterSignature(registers)) {
            return new Tagged("光伏逆变器", fillZeroTemplate(nameInverter(registers), 32008, 32009, 32010), 0.78);
        }
        if (looksLikeMeter(registers, values)) {
            return new Tagged("三相多功能电表", nameMeter(registers, values), 0.85);
        }
        int k16 = findPhaseTripleU16(registers, values);
        if (k16 >= 0) {
            return new Tagged("三相多功能电表", nameMeterWord(registers, k16), 0.75);
        }
        long narrow = registers.stream()
                .filter(p -> p.type() == RawType.U16 || p.type() == RawType.S16).count();
        if (!registers.isEmpty() && narrow >= registers.size() * 0.7) {
            return new Tagged("通用 PLC", nameGeneric(registers), 0.5);
        }
        return new Tagged("UNRECOGNIZED", nameGeneric(registers), 0.3);
    }

    /**
     * 模板补点：有些测点的值<b>恒为 0</b>，靠数值永远推不出来，只能由设备族模板给出。
     *
     * <p>典型例子是华为 SUN2000 的三个告警字 32008/32009/32010——设备正常时它们就是 0，
     * 而相邻十几个寄存器也全是 0，从数据上完全不可区分。这类点必须"模板说它在哪，它就在哪"。</p>
     *
     * <p>只有在候选点已覆盖该地址（min ≤ addr ≤ max）时才补，避免凭空造出设备没有的地址。</p>
     */
    private static List<Point> fillZeroTemplate(List<Point> pts, int... addrs) {
        int min = pts.stream().mapToInt(Point::addr).min().orElse(Integer.MAX_VALUE);
        int max = pts.stream().mapToInt(Point::addr).max().orElse(Integer.MIN_VALUE);
        java.util.Set<Integer> have = pts.stream().map(Point::addr)
                .collect(java.util.stream.Collectors.toSet());
        List<Point> out = new ArrayList<>(pts);
        for (int a : addrs) {
            if (have.contains(a) || a < min || a > max) {
                continue;
            }
            out.add(new Point("Alarm" + (a - 32008 + 1), "告警字 " + a, 3, a,
                    RawType.U16, Endian.AB, 1.0, 0.0, "", 0.4));
        }
        out.sort((x, y) -> Integer.compare(x.addr(), y.addr()));
        return out;
    }

    /**
     * 光伏逆变器签名：信息区在 3 万段、运行数据在 3.2 万段（华为 SUN2000 系列布局）。
     *
     * <p>与"FC04 + 3000 段"的合成逆变器是两种不同签名，各自独立判定——
     * 模板匹配靠的是区域指纹，不是设备名。</p>
     */
    private static boolean looksLikeInverterSignature(List<Point> pts) {
        boolean info = pts.stream().anyMatch(p -> p.addr() >= 30000 && p.addr() < 30200);
        boolean run = pts.stream().anyMatch(p -> p.addr() >= 32000 && p.addr() < 32200);
        return info && run;
    }

    /**
     * word 型电表的三相连：安科瑞 ACR 这类表全部是 16 位 word + 小数点位号，
     * UA/UB/UC 在地址上连续、量级接近，同样可以做指纹。
     */
    private static int findPhaseTripleU16(List<Point> pts, Map<Integer, Double> values) {
        List<Point> w = pts.stream()
                .filter(p -> p.type() == RawType.U16 || p.type() == RawType.S16)
                .sorted((a, b) -> Integer.compare(a.addr(), b.addr()))
                .toList();
        for (int i = 0; i + 2 < w.size(); i++) {
            Point a = w.get(i);
            Point b = w.get(i + 1);
            Point c = w.get(i + 2);
            if (b.addr() != a.addr() + 1 || c.addr() != a.addr() + 2) {
                continue;
            }
            Double va = values.get(a.addr());
            Double vb = values.get(b.addr());
            Double vc = values.get(c.addr());
            if (va == null || vb == null || vc == null) {
                continue;
            }
            double min = Math.min(va, Math.min(vb, vc));
            double max = Math.max(va, Math.max(vb, vc));
            if (min >= 500 && max <= 6000 && max / min <= 1.05) {
                return i;
            }
        }
        return -1;
    }

    /** word 型电表只给第一个三相连命名，其余保持通用名——宁可少标，不要标错。 */
    private static List<Point> nameMeterWord(List<Point> pts, int k) {
        List<Point> all = new ArrayList<>(pts);
        all.sort((a, b) -> Integer.compare(a.addr(), b.addr()));
        String[] codes = {"Ua", "Ub", "Uc"};
        List<Point> out = new ArrayList<>();
        int wi = -1;
        for (Point p : all) {
            if (p.type() == RawType.U16 || p.type() == RawType.S16) {
                wi++;
            }
            if (wi >= k && wi < k + 3) {
                out.add(new Point(codes[wi - k], codes[wi - k], p.fc(), p.addr(),
                        p.type(), p.endian(), p.scale(), p.offset(), "V", p.confidence()));
            } else {
                out.add(p);
            }
        }
        return out;
    }

    /**
     * 在 f32 点里找「地址连续、量级接近」的三连——三相电压平衡就是最好的指纹。
     * 不能只看地址最小的三个 f32：真实设备常把电能量也放在低地址且是 f32。
     */
    private static int findPhaseTriple(List<Point> f32, Map<Integer, Double> values) {
        for (int i = 0; i + 2 < f32.size(); i++) {
            Point a = f32.get(i);
            Point b = f32.get(i + 1);
            Point c = f32.get(i + 2);
            if (b.addr() != a.addr() + 2 || c.addr() != a.addr() + 4) {
                continue;
            }
            Double va = values.get(a.addr());
            Double vb = values.get(b.addr());
            Double vc = values.get(c.addr());
            if (va == null || vb == null || vc == null) {
                continue;
            }
            if (va < 100 || va > 5000 || vb < 100 || vb > 5000 || vc < 100 || vc > 5000) {
                continue;
            }
            double min = Math.min(va, Math.min(vb, vc));
            double max = Math.max(va, Math.max(vb, vc));
            if (max / min <= 1.15) {
                return i;
            }
        }
        return -1;
    }

    private static boolean looksLikeMeter(List<Point> pts, Map<Integer, Double> values) {
        List<Point> f32 = pts.stream()
                .filter(p -> p.type() == RawType.F32)
                .sorted((a, b) -> Integer.compare(a.addr(), b.addr()))
                .toList();
        return f32.size() >= 4 && findPhaseTriple(f32, values) >= 0;
    }

    /**
     * 电表命名：只取 f32 点（配置区是 16 位，不能抢名字），
     * 从三相电压三连所在位置开始编号，按首值判断「线电压 380 起」还是「相电压 220 起」。
     */
    private static List<Point> nameMeter(List<Point> pts, Map<Integer, Double> values) {
        List<Point> f32 = new ArrayList<>(pts.stream()
                .filter(p -> p.type() == RawType.F32)
                .sorted((a, b) -> Integer.compare(a.addr(), b.addr()))
                .toList());
        int k = Math.max(0, findPhaseTriple(f32, values));
        boolean lineFirst = k < f32.size()
                && values.getOrDefault(f32.get(k).addr(), 0.0) > 300;

        String[] codes = lineFirst
                ? new String[]{"Uab", "Ubc", "Uca", "Ua", "Ub", "Uc", "Ia", "Ib", "Ic", "Pt", "Qt", "PFt", "Freq", "Ep"}
                : new String[]{"Ua", "Ub", "Uc", "Ia", "Ib", "Ic", "P", "PF", "Freq", "Ep"};
        String[] units = lineFirst
                ? new String[]{"V", "V", "V", "V", "V", "V", "A", "A", "A", "W", "var", "", "Hz", "kWh"}
                : new String[]{"V", "V", "V", "A", "A", "A", "kW", "", "Hz", "kWh"};

        List<Point> out = new ArrayList<>();
        List<Point> all = new ArrayList<>(pts);
        all.sort((a, b) -> Integer.compare(a.addr(), b.addr()));
        int fi = -1;
        for (Point p : all) {
            if (p.type() != RawType.F32) {
                // 配置区等非 f32 点原样保留，不能被 f32 命名挤掉
                out.add(p);
                continue;
            }
            fi++;
            int idx = fi - k;
            if (idx >= 0 && idx < codes.length) {
                RawType t = p.type();
                if (("kW".equals(units[idx]) || "W".equals(units[idx])) && t == RawType.U32) {
                    t = RawType.S32;
                }
                out.add(new Point(codes[idx], codes[idx], p.fc(), p.addr(), t, p.endian(),
                        p.scale(), p.offset(), units[idx], p.confidence()));
            } else {
                out.add(p);
            }
        }
        return out;
    }

    private static List<Point> nameThermostat(List<Point> pts) {
        String[] codes = {"Temp", "Setpoint", "Humidity"};
        String[] units = {"°C", "°C", "%RH"};
        List<Point> sorted = new ArrayList<>(pts);
        sorted.sort((a, b) -> a.fc() != b.fc()
                ? Integer.compare(a.fc(), b.fc())
                : Integer.compare(a.addr(), b.addr()));
        List<Point> out = new ArrayList<>();
        int i = 0;
        for (Point p : sorted) {
            if (p.fc() == 3 && i < codes.length) {
                RawType t = ("°C".equals(units[i]) && p.type() == RawType.U16) ? RawType.S16 : p.type();
                out.add(new Point(codes[i], codes[i], p.fc(), p.addr(), t, p.endian(),
                        p.scale(), p.offset(), units[i], p.confidence()));
                i++;
            } else if (p.fc() == 1 || p.fc() == 2) {
                out.add(new Point("Relay" + (p.addr() + 1), "继电器" + (p.addr() + 1),
                        p.fc(), p.addr(), p.type(), p.endian(), 1, 0, "", p.confidence()));
            } else {
                out.add(p);
            }
        }
        return out;
    }

    private static List<Point> nameInverter(List<Point> pts) {
        String[] codes = {"DC_V", "DC_I", "AC_P", "AC_V", "Temp"};
        String[] units = {"V", "A", "W", "V", "°C"};
        return rename(pts, codes, units);
    }

    private static List<Point> nameSensor(List<Point> pts) {
        String[] codes = {"Level", "Pressure", "Flow"};
        String[] units = {"mm", "kPa", "L/min"};
        return rename(pts, codes, units);
    }

    private static List<Point> rename(List<Point> pts, String[] codes, String[] units) {
        List<Point> sorted = new ArrayList<>(pts);
        sorted.sort((a, b) -> Integer.compare(a.addr(), b.addr()));
        List<Point> out = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            Point p = sorted.get(i);
            if (i < codes.length) {
                // 领域先验：温度为有符号量，有功可正可负 —— 按语义修正符号而不是按字节猜
                RawType t = p.type();
                if ("°C".equals(units[i]) && t == RawType.U16) {
                    t = RawType.S16;
                }
                if (("kW".equals(units[i]) || "W".equals(units[i])) && t == RawType.U32) {
                    t = RawType.S32;
                }
                out.add(new Point(codes[i], codes[i], p.fc(), p.addr(), t, p.endian(),
                        p.scale(), p.offset(), units[i], p.confidence()));
            } else {
                out.add(p);
            }
        }
        return out;
    }

    private static List<Point> nameGeneric(List<Point> pts) {
        List<Point> out = new ArrayList<>();
        for (Point p : pts) {
            out.add(new Point("R" + p.addr(), "寄存器 " + p.addr(), p.fc(), p.addr(),
                    p.type(), p.endian(), p.scale(), p.offset(), "", p.confidence()));
        }
        return out;
    }
}
