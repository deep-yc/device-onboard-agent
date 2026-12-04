package io.github.deepyc.onboard.engine;

import io.github.deepyc.onboard.frame.Response;
import io.github.deepyc.onboard.model.Range;

import java.util.ArrayList;
import java.util.List;

/**
 * 地址拓扑扫描。
 *
 * <p>三个手段叠加，避免"一地址一帧"：</p>
 * <ol>
 *   <li>16 个寄存器一格做块读——一次覆盖 16 个地址；</li>
 *   <li>块读失败时二分找块内第一个有效地址，再向右试探最长连续长度；</li>
 *   <li>连续空块时按 16→32→64 指数跳过空白区（上限 64），
 *       并在命中后<b>回退 64 个地址找真实起点</b>，避免跳过头。</li>
 * </ol>
 */
public final class AddressMapper {

    private static final int BLOCK = 16;
    private static final int MAX_SKIP_BLOCKS = 4;
    private static final int[] RUN_CANDIDATES = {125, 64, 32, 16, 8, 4, 2, 1};

    private final ProbeCtx ctx;

    public AddressMapper(ProbeCtx ctx) {
        this.ctx = ctx;
    }

    public List<Range> map(int fc, int ceiling) {
        return mapIn(fc, 0, ceiling);
    }

    /**
     * 在 [lo, hi] 区间内做地址拓扑扫描。
     *
     * <p>先验窗口扫描（{@code ProbeEngine#REG_WINDOWS}）靠它逐窗推进，
     * 这样扫描上限不再是一个"要么全对要么整台漏掉"的单一数字。</p>
     */
    public List<Range> mapIn(int fc, int lo, int hi) {
        List<Range> out = new ArrayList<>();
        int addr = lo;
        int failStreak = 0;
        while (addr <= hi && !ctx.budget().exhausted()) {
            int qty = Math.min(BLOCK, hi - addr + 1);
            Response r = ctx.read(fc, addr, qty);
            if (r.ok()) {
                int start = addr;
                if (failStreak > 0) {
                    // 只有在发生过跳跃时才回退找真实起点，否则会原地打转
                    int s = firstValid(fc, Math.max(lo, addr - BLOCK * MAX_SKIP_BLOCKS), addr);
                    if (s >= 0) {
                        start = s;
                    }
                }
                int run = longestRun(fc, start, hi);
                if (start + run <= addr) {
                    start = addr;
                    run = qty;
                }
                out.add(new Range(start, start + run - 1));
                addr = start + run;
                failStreak = 0;
                continue;
            }
            // 先用块首与块中点两个便宜的探针判断，避免每个空块都付一次二分的代价
            Response mid = ctx.read(fc, addr + qty / 2, 1);
            int first;
            if (mid.ok()) {
                first = firstValid(fc, addr, addr + qty - 1);
            } else {
                Response head = ctx.read(fc, addr, 1);
                first = head.ok() ? addr : -1;
            }
            if (first < 0) {
                failStreak++;
                addr += qty * Math.min(1 << failStreak, MAX_SKIP_BLOCKS);
                continue;
            }
            int run = longestRun(fc, first, hi);
            if (run <= 0) {
                addr = first + 1;
                failStreak = 0;
                continue;
            }
            out.add(new Range(first, first + run - 1));
            addr = first + run;
            failStreak = 0;
        }
        return merge(out);
    }

    private static List<Range> merge(List<Range> in) {
        List<Range> sorted = new ArrayList<>(in);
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
    }

    private int firstValid(int fc, int lo, int hi) {
        int l = lo;
        int h = hi;
        while (l < h) {
            int mid = (l + h) >>> 1;
            if (ctx.read(fc, mid, 1).ok()) {
                h = mid;
            } else {
                l = mid + 1;
            }
        }
        return ctx.read(fc, l, 1).ok() ? l : -1;
    }

    private int longestRun(int fc, int from, int ceiling) {
        for (int q : RUN_CANDIDATES) {
            if (from + q - 1 > ceiling) {
                continue;
            }
            if (ctx.read(fc, from, q).ok()) {
                return q;
            }
        }
        return 0;
    }
}
