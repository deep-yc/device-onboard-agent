package io.github.deepyc.onboard.engine;

import io.github.deepyc.onboard.frame.Response;
import io.github.deepyc.onboard.model.Budget;
import io.github.deepyc.onboard.model.Point;
import io.github.deepyc.onboard.model.ProbeResult;
import io.github.deepyc.onboard.model.Range;
import io.github.deepyc.onboard.plan.Planner;
import io.github.deepyc.onboard.transport.ModbusTransport;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 探测主流程。
 *
 * <pre>
 * LINK_CHECK → UNIT_SCAN → FC_FINGERPRINT → ADDRESS_MAP → TYPE_INFER → TAG → VERIFY
 * </pre>
 */
public final class ProbeEngine {

    private static final int BIT_CEILING = 256;
    private static final int HARD_CEILING = 65535;

    /**
     * 常见工业设备的地址先验窗口（0 基）。
     *
     * <p>依据：本项目三台手册设备的实测布局 + 常见 PLC/仪表分布。
     * 用一组窗口代替"单一扫描上限"，是因为真实设备的测量区可以落在任意高处——
     * 华为 SUN2000 的信息区在 30000、运行数据在 32000，任何 3200/8500 这种单一上限都会整台漏掉。</p>
     */
    private static final int[][] REG_WINDOWS = {
            {0, 999},         // 仪表/PLC 常用低地址区（ACR 0x0000–0x0042）
            {3000, 3999},     // 逆变器/传感器 3000 段
            {4000, 4300},     // 电能区 0x101E 段（DTSU666 4126 起）
            {8000, 8400},     // 0x2000 段（DTSU666 测量区 8192 起）
            {10000, 10250},   // 万位段
            {20000, 20300},   // 2 万位段
            {30000, 30120},   // SUN2000 信息区
            {32000, 32160}    // SUN2000 状态与运行数据区
    };

    private final Planner planner;
    private final int ceiling;
    private final TypeInferrer inferrer = new TypeInferrer();
    private final Tagger tagger = new Tagger();

    public ProbeEngine(Planner planner, int ceiling) {
        this.planner = planner;
        this.ceiling = ceiling;
    }

    public ProbeResult run(ModbusTransport t) {
        Budget budget = Budget.defaults();
        ProbeCtx ctx = new ProbeCtx(t, budget);
        long t0 = System.currentTimeMillis();

        if (!linkCheck(ctx)) {
            return result(ctx, t0, "OFFLINE");
        }
        if (!scanUnit(ctx)) {
            return result(ctx, t0, "NO_UNIT");
        }
        fingerprint(ctx);
        if (ctx.supportedFcs().isEmpty()) {
            return result(ctx, t0, "NO_FC");
        }
        mapAddresses(ctx);
        infer(ctx);
        return result(ctx, t0, null);
    }

    private boolean linkCheck(ProbeCtx ctx) {
        try {
            ctx.readUnit(1, 3, 0, 1);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 从站扫描：任何非 0x0B 的响应都说明该从站号命中（哪怕是 0x02 非法地址）。 */
    private boolean scanUnit(ProbeCtx ctx) {
        for (int u : planner.rankUnits()) {
            try {
                Response r = ctx.readUnit(u, 3, 0, 1);
                if (r.exceptionCode() != null && r.exceptionCode() == 0x0B) {
                    continue;
                }
                ctx.unit(u);
                return true;
            } catch (RuntimeException e) {
                // 该从站号无响应，继续
            }
        }
        return false;
    }

    /** 功能码指纹：0x01 表示不支持，其余（正常或 0x02）表示支持。 */
    private void fingerprint(ProbeCtx ctx) {
        for (int fc : planner.rankFunctionCodes()) {
            try {
                Response r = ctx.read(fc, 0, 1);
                if (r.exceptionCode() != null && r.exceptionCode() == 1) {
                    continue;
                }
                ctx.supportedFcs().add(fc);
            } catch (RuntimeException e) {
                // 忽略
            }
        }
    }

    private void mapAddresses(ProbeCtx ctx) {
        AddressMapper mapper = new AddressMapper(ctx);
        for (int fc : new ArrayList<>(ctx.supportedFcs())) {
            if (fc == 1 || fc == 2) {
                ctx.setRanges(fc, mapper.mapIn(fc, 0, BIT_CEILING));
                continue;
            }
            // 按"常见设备地址先验"逐窗扫描，而不是从 0 一路扫到单一上限。
            // 真实设备的测量区可能落在 0 / 0x2000 / 30000 / 32000 等任意高处，
            // 用一个 ceiling 数字兜住所有机型是不可能的（SUN2000 就在 30000 以上）。
            List<Range> all = new ArrayList<>();
            for (int[] w : REG_WINDOWS) {
                if (ctx.budget().exhausted()) {
                    break;
                }
                all.addAll(mapper.mapIn(fc, w[0], Math.min(w[1], HARD_CEILING)));
            }
            ctx.setRanges(fc, all);
        }
        ctx.mergeRanges();
    }

    private void infer(ProbeCtx ctx) {
        List<Point> points = new ArrayList<>();
        Map<Integer, Double> values = new LinkedHashMap<>();

        for (int fc : ctx.supportedFcs()) {
            for (Range r : ctx.ranges().getOrDefault(fc, List.of())) {
                if (r.length() <= 0) {
                    continue;
                }
                if (fc == 3 || fc == 4) {
                    int qty = Math.min(125, r.length());
                    Response a = ctx.read(fc, r.start(), qty);
                    if (!a.ok()) {
                        continue;
                    }
                    ctx.transport().invalidateCache();
                    Response b = ctx.read(fc, r.start(), qty);
                    if (!b.ok()) {
                        continue;
                    }
                    TypeInferrer.InferResult ir = inferrer.infer(fc, r, a.data(), b.data());
                    points.addAll(ir.points());
                    values.putAll(ir.values());
                } else {
                    int qty = Math.min(2000, r.length());
                    Response a = ctx.read(fc, r.start(), qty);
                    if (!a.ok()) {
                        continue;
                    }
                    TypeInferrer.InferResult ir = inferrer.inferBits(fc, r, a.data());
                    points.addAll(ir.points());
                    values.putAll(ir.values());
                }
            }
        }

        Tagger.Tagged tagged = tagger.tag(points, values);
        ctx.template(tagged.template());
        ctx.points().addAll(tagged.points());
        ctx.confidence(tagged.points().stream().mapToDouble(Point::confidence).average().orElse(0));
    }

    private ProbeResult result(ProbeCtx ctx, long t0, String forcedStatus) {
        String status = forcedStatus;
        if (status == null) {
            if (!"UNRECOGNIZED".equals(ctx.template()) && ctx.points().size() >= 3) {
                status = "SUCCESS";
            } else if (!ctx.points().isEmpty()) {
                status = "PARTIAL";
            } else {
                status = "UNRECOGNIZED";
            }
        }
        long ms = System.currentTimeMillis() - t0;
        return new ProbeResult(status, ctx.template(), Math.max(ctx.unit(), 0),
                List.copyOf(ctx.points()), ctx.budget().frames(), ms,
                round(ctx.confidence()), List.copyOf(ctx.audit()));
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
