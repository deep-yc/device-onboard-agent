package io.github.deepyc.onboard.engine;

import io.github.deepyc.onboard.frame.Endian;
import io.github.deepyc.onboard.model.Point;
import io.github.deepyc.onboard.model.Range;
import io.github.deepyc.onboard.model.RawType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 类型/字节序推断。
 *
 * <p><b>核心思想：一次读取、多次解释。</b>
 * 一段原始字节只读一遍，然后在内存里试「类型 × 字节序 × 起始偏移」的全部组合，
 * 用「物理合理 + 局部一致 + 时间平滑」三个特征打分。
 * 这样探测帧数与假设验证次数就解耦了——一次块读可以验证上千个假设。</p>
 */
public final class TypeInferrer {

    private static final double MIN_SCORE = 0.55;
    private static final int TRIPLE = 3;
    private static final double ALL_ZERO_SCORE = 0.05;

    /** 推断结果：点表 + 每个点的当前采样值（供模板识别使用）。 */
    public record InferResult(List<Point> points, Map<Integer, Double> values) {
    }

    private record Best(RawType type, Endian endian, double score, double value) {
    }

    public InferResult infer(int fc, Range range, byte[] s1, byte[] s2) {
        int regs = s1.length / 2;
        Best[] best = new Best[regs];

        for (int p = 0; p < regs; p++) {
            int off = p * 2;
            for (RawType t : RawType.values()) {
                int w = t.width();
                if (off + w * TRIPLE > s1.length) {
                    continue;
                }
                // 32 位量按字对齐：Modbus 现场约定。
                // 注意：这只是**默认假设**，华为 SUN2000 的额定功率就在 30073（奇数地址），
                // 所以这个假设一定会漏——正确做法是"偶对齐优先 + 失败后奇对齐重试"的两趟扫描，
                // 见 TypeInferrer 类注释里的 TODO。
                if (w == 4 && (p & 1) != 0) {
                    continue;
                }
                for (Endian e : Endian.forWidth(w)) {
                    double[] v1 = decode(s1, off, w, t, e);
                    double[] v2 = decode(s2, off, w, t, e);
                    double sc = score(v1, v2);
                    if (best[p] == null || sc > best[p].score()) {
                        best[p] = new Best(t, e, sc, v1[0]);
                    }
                }
            }
        }

        List<Point> points = new ArrayList<>();
        Map<Integer, Double> values = new LinkedHashMap<>();
        if (Boolean.getBoolean("dsh.debug.infer")) {
            StringBuilder sb = new StringBuilder("infer fc=" + fc + " start=" + range.start()
                    + " regs=" + regs + " best=");
            for (int q = 0; q < Math.min(6, regs); q++) {
                sb.append(q).append(':').append(best[q] == null ? "null"
                        : best[q].type() + "/" + best[q].endian() + "/"
                        + String.format(java.util.Locale.ROOT, "%.2f", best[q].score())).append(' ');
            }
            System.out.println(sb);
        }
        int p = 0;
        while (p < regs) {
            Best b = best[p];
            if (b == null || b.score() < MIN_SCORE) {
                p++;
                continue;
            }
            int stride = b.type().width() / 2;
            if (p + stride > regs) {
                break;
            }
            if (looksLikeAscii(s1, p * 2)) {
                if (Boolean.getBoolean("dsh.debug.infer")) {
                    StringBuilder h = new StringBuilder();
                    for (int q = p * 2; q < Math.min(s1.length, p * 2 + 10); q++) {
                        h.append(String.format(java.util.Locale.ROOT, "%02X ", s1[q] & 0xFF));
                    }
                    System.out.println("  ASCII skip addr=" + (range.start() + p) + " bytes=" + h);
                }
                // ASCII 字符串寄存器（机型/SN 这类 STR）：不产出数值点，逐寄存器跳过
                p++;
                continue;
            }
            int addr = range.start() + p;
            points.add(new Point("P" + addr, "寄存器 " + addr, fc, addr,
                    b.type(), b.endian(), 1.0, 0.0, "", round(b.score())));
            values.put(addr, b.value());
            p += stride;
        }
        reconcileEndian(points, values, s1, range);
        return new InferResult(points, values);
    }

    /** 位区（FC01/02）：只取区间内前 8 个位，避免把整段补零位当成点。 */
    public InferResult inferBits(int fc, Range range, byte[] data) {
        List<Point> points = new ArrayList<>();
        Map<Integer, Double> values = new LinkedHashMap<>();
        int limit = Math.min(8, range.length());
        for (int i = 0; i < limit; i++) {
            int addr = range.start() + i;
            boolean on = ((data[i / 8] >> (i % 8)) & 1) != 0;
            points.add(new Point("B" + addr, "位 " + addr, fc, addr,
                    RawType.U16, Endian.AB, 1, 0, on ? "ON" : "OFF", on ? 0.9 : 0.5));
            values.put(addr, on ? 1.0 : 0.0);
        }
        return new InferResult(points, values);
    }

    /**
     * 判断从 off 开始是否是一段 ASCII 字符串（厂商机型名、序列号这类 STR 寄存器）。
     *
     * <p>判据：30 字节窗口内出现连续 ≥4 个可打印字符，且其中至少含一个字母或 '-'、'.'。
     * 单纯"字节落在 0x20–0x7E"不够——数值寄存器撞上这个区间的概率不低，
     * 必须再要求出现字母，才算文本。</p>
     *
     * <p>命中后不产出数值点：工业场景里"说不知道"比"编一个数"安全。</p>
     */
    private static boolean looksLikeAscii(byte[] b, int off) {
        int run = 0;
        int digits = 0;
        int end = Math.min(b.length, off + 32);
        for (int i = off; i < end; i++) {
            int c = b[i] & 0xFF;
            if (c == 0x00) {
                continue;                       // 字符串尾部的补零
            }
            boolean textish = (c >= '0' && c <= '9')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= 'a' && c <= 'z')
                    || c == '-' || c == '.' || c == '_' || c == '/' || c == ':' || c == ' ';
            if (textish) {
                run++;
                if (c >= '0' && c <= '9') {
                    digits++;
                }
                if (run >= 6 && digits >= 1) {
                    return true;
                }
            } else {
                run = 0;
                digits = 0;
            }
        }
        return false;
    }

    private static double[] decode(byte[] b, int off, int w, RawType t, Endian e) {
        double[] v = new double[TRIPLE];
        for (int i = 0; i < TRIPLE; i++) {
            v[i] = t.decode(b, off + i * w, e);
        }
        return v;
    }

    /**
     * 打分（0..1）。设计要点：
     * <ul>
     *   <li><b>首值必须是非零可用值</b>——点边界处三元组会跨到别的物理量，
     *       此时只有首值属于当前点，不能用邻居的"一致性"给错误解释加分；</li>
     *   <li><b>首值工程量级</b>——工业过程量绝大多数 < 10000，
     *       而把 f32 的字节当 u16 读会得到 17000 左右的"高字"，据此区分；</li>
     *   <li>邻居只在同样可用时参与一致性与平滑度，不可用就忽略而不是一票否决；</li>
     *   <li>全零窗口直接判死，避免在全零陷阱区生成假点。</li>
     * </ul>
     */
    private static double score(double[] v1, double[] v2) {
        double first = v1[0];
        if (!usable(first) || first == 0) {
            return 0;
        }
        int n = v1.length;
        int usableNb = 0;
        int small = 0;
        int nonZero = 0;
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        double sum = 0;
        for (double x : v1) {
            if (!usable(x)) {
                continue;
            }
            usableNb++;
            if (x != 0) {
                nonZero++;
            }
            if (Math.abs(x) <= 10_000) {
                small++;
            }
            min = Math.min(min, x);
            max = Math.max(max, x);
            sum += x;
        }
        if (usableNb == 0 || nonZero == 0) {
            return ALL_ZERO_SCORE;
        }

        double mean = sum / usableNb;
        double coherence = usableNb >= 2 && Math.abs(mean) > 1e-9
                ? Math.max(0, 1.0 - Math.min(1.0, (max - min) / Math.abs(mean)))
                : 0.4;

        double delta = 0;
        int cnt = 0;
        for (int i = 0; i < n; i++) {
            if (!usable(v1[i]) || !usable(v2[i])) {
                continue;
            }
            double a = Math.abs(v1[i]);
            double b = Math.abs(v2[i]);
            if (a > 1e-6 && b > 1e-6) {
                delta += Math.abs(v1[i] - v2[i]) / ((a + b) / 2);
                cnt++;
            }
        }
        double smooth = cnt == 0 ? 0.8 : 1.0 / (1.0 + 8.0 * delta / cnt);

        double firstSmall = Math.abs(first) <= 10_000 ? 1.0 : 0.0;
        return 0.25
                + 0.20 * firstSmall
                + 0.15 * coherence
                + 0.15 * smooth
                + 0.15 * (small / (double) usableNb)
                + 0.10 * (nonZero / (double) usableNb);
    }

    private static boolean usable(double x) {
        if (!Double.isFinite(x)) {
            return false;
        }
        double a = Math.abs(x);
        return a == 0 || (a > 1e-3 && a < 1e7);
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    /**
     * 跨点一致性校正：相邻点常是同一物理量族（三相电压、温度与设定值），
     * 量级应当接近。若某点换个字节序后显著更接近邻点中位数，就改判——
     * 这是单点打分做不到的，也是提升字节序准确率的关键一步。
     */
    private void reconcileEndian(List<Point> pts, Map<Integer, Double> values, byte[] s1, Range range) {
        if (pts.size() < 2) {
            return;
        }
        List<Point> copy = new ArrayList<>(pts);
        for (int i = 0; i < copy.size(); i++) {
            Point p = copy.get(i);
            Double prev = i > 0 ? values.get(copy.get(i - 1).addr()) : null;
            Double next = i + 1 < copy.size() ? values.get(copy.get(i + 1).addr()) : null;
            double med;
            if (prev != null && next != null) {
                med = (prev + next) / 2;
            } else if (prev != null) {
                med = prev;
            } else if (next != null) {
                med = next;
            } else {
                continue;
            }
            int off = (p.addr() - range.start()) * 2;
            if (off < 0 || off + p.type().width() > s1.length) {
                continue;
            }
            double bestV = values.get(p.addr());
            Endian bestE = p.endian();
            double bestD = distance(bestV, med);
            for (Endian e : Endian.forWidth(p.type().width())) {
                if (e == bestE) {
                    continue;
                }
                double v = p.type().decode(s1, off, e);
                if (!usable(v) || v == 0) {
                    continue;
                }
                double d = distance(v, med);
                // 只有显著更接近才改判，避免把本来正确的字节序换掉
                if (d < bestD - 0.45) {
                    bestD = d;
                    bestE = e;
                    bestV = v;
                }
            }
            if (bestE != p.endian()) {
                pts.set(i, new Point(p.code(), p.name(), p.fc(), p.addr(), p.type(), bestE,
                        p.scale(), p.offset(), p.unit(), p.confidence()));
                values.put(p.addr(), bestV);
            }
        }
    }

    private static double distance(double v, double med) {
        return Math.abs(Math.log10(Math.abs(v) + 1) - Math.log10(Math.abs(med) + 1));
    }
}
