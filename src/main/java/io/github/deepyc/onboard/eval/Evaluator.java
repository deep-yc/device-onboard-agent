package io.github.deepyc.onboard.eval;

import io.github.deepyc.onboard.engine.ProbeEngine;
import io.github.deepyc.onboard.model.Point;
import io.github.deepyc.onboard.model.ProbeResult;
import io.github.deepyc.onboard.model.RawType;
import io.github.deepyc.onboard.plan.DeterministicPlanner;
import io.github.deepyc.onboard.sim.DeviceSpec;
import io.github.deepyc.onboard.sim.Devices;
import io.github.deepyc.onboard.transport.ModbusTcpTransport;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 评测：把识别结果与模拟器的"标准答案"逐点对照。 */
public final class Evaluator {

    public record Row(String device, String source, String expect, String actual, boolean templateOk,
                      int gt, int found, int strictOk, int looseOk,
                      int frames, int baseFrames, long ms) {
    }

    private Evaluator() {
    }

    public static List<Row> run(List<Devices.SimDevice> devices, int ceiling, boolean withBaseline) {
        List<Row> rows = new ArrayList<>();
        for (Devices.SimDevice d : devices) {
            ProbeResult r;
            try (ModbusTcpTransport t = new ModbusTcpTransport("127.0.0.1", d.port(), 1000, 2000)) {
                r = new ProbeEngine(new DeterministicPlanner(), ceiling).run(t);
            } catch (RuntimeException e) {
                rows.add(new Row(d.key(), d.source(), d.template(), "ERROR", false,
                        0, 0, 0, 0, 0, 0, 0));
                continue;
            }
            List<DeviceSpec.Reg> gt = d.spec().regs().stream()
                    .filter(x -> x.fc() == 3 || x.fc() == 4).toList();
            List<Point> got = r.points().stream()
                    .filter(p -> p.fc() == 3 || p.fc() == 4).toList();

            int strict = 0;
            int loose = 0;
            for (DeviceSpec.Reg g : gt) {
                for (Point p : got) {
                    if (p.addr() != g.addr() || p.fc() != g.fc()) {
                        continue;
                    }
                    if (p.type() == g.type() && p.endian() == g.endian()) {
                        strict++;
                    }
                    if (p.type().width() == g.type().width() && p.endian() == g.endian()) {
                        loose++;
                    }
                    break;
                }
            }
            int base = withBaseline ? Baseline.run("127.0.0.1", d.port(), ceiling).frames() : 0;
            rows.add(new Row(d.key(), d.source(), d.template(), r.template(),
                    d.template().equals(r.template()),
                    gt.size(), got.size(), strict, loose,
                    r.frames(), base, r.elapsedMs()));
        }
        return rows;
    }

    public static String markdown(List<Row> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("| 设备 | 来源 | 期望模板 | 识别结果 | 模板 | 真值点 | 识别点 | 严格正确 | 宽松正确 | Agent帧 | 枚举帧 | 提速 | 耗时 |\n");
        sb.append("|---|---|---|:--:|:--:|---:|---:|---:|---:|---:|---:|---:|---:|\n");
        int sumAgent = 0;
        int sumBase = 0;
        int sumGt = 0;
        int sumStrict = 0;
        int sumLoose = 0;
        int tplOk = 0;
        for (Row r : rows) {
            double speed = r.baseFrames() > 0 && r.frames() > 0
                    ? (double) r.baseFrames() / r.frames() : 0;
            sb.append(String.format(Locale.ROOT,
                    "| %s | %s | %s | %s | %s | %d | %d | %d | %d | %d | %d | %.1fx | %dms |%n",
                    r.device(), r.source(), r.expect(), r.actual(), r.templateOk() ? "✅" : "❌",
                    r.gt(), r.found(), r.strictOk(), r.looseOk(),
                    r.frames(), r.baseFrames(), speed, r.ms()));
            sumAgent += r.frames();
            sumBase += r.baseFrames();
            sumGt += r.gt();
            sumStrict += r.strictOk();
            sumLoose += r.looseOk();
            if (r.templateOk()) {
                tplOk++;
            }
        }
        sb.append('\n');
        sb.append(String.format(Locale.ROOT, "- 设备识别准确率：**%d/%d = %.0f%%**%n",
                tplOk, rows.size(), 100.0 * tplOk / rows.size()));
        sb.append(String.format(Locale.ROOT, "- 点覆盖完整率：**%d/%d = %.0f%%**%n",
                sumLoose, sumGt, 100.0 * sumLoose / Math.max(1, sumGt)));
        sb.append(String.format(Locale.ROOT, "- 严格正确率（类型+字节序）：**%d/%d = %.0f%%**%n",
                sumStrict, sumGt, 100.0 * sumStrict / Math.max(1, sumGt)));
        sb.append(String.format(Locale.ROOT, "- 总探测帧数：Agent **%d** vs 枚举 **%d**（%.1fx）%n",
                sumAgent, sumBase, sumAgent == 0 ? 0 : (double) sumBase / sumAgent));
        return sb.toString();
    }

    public static String console(List<Row> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%-18s %-14s %-10s %-14s %-4s %-8s %-7s%n",
                "device", "source", "expect", "actual", "tpl", "gt/found", "frames"));
        for (Row r : rows) {
            sb.append(String.format("%-18s %-14s %-10s %-14s %-4s %-8s %-7d%n",
                    r.device(), r.source(), r.expect(), r.actual(),
                    r.templateOk() ? "OK" : "NG",
                    r.gt() + "/" + r.found(), r.frames()));
        }
        return sb.toString();
    }
}
