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
            int cel = (fc == 1 || fc == 2) ? BIT_CEILING : ceiling;
            ctx.setRanges(fc, mapper.map(fc, cel));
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
