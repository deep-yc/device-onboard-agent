package io.github.deepyc.onboard.plan;

import java.util.ArrayList;
import java.util.List;

/**
 * 确定性规划器（默认启用，零依赖）。
 *
 * <p>排序依据来自现场经验：TCP 网关绝大多数从站号是 1；寄存器区比位区常见；
 * FC03 比 FC04 常见。</p>
 */
public final class DeterministicPlanner implements Planner {

    @Override
    public List<Integer> rankUnits() {
        List<Integer> units = new ArrayList<>();
        units.add(1);
        for (int i = 2; i <= 16; i++) {
            units.add(i);
        }
        units.add(247);
        units.add(255);
        return units;
    }

    @Override
    public List<Integer> rankFunctionCodes() {
        return List.of(3, 4, 1, 2);
    }

    @Override
    public String name() {
        return "deterministic";
    }
}
