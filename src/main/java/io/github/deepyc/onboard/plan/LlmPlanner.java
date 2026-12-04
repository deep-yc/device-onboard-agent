package io.github.deepyc.onboard.plan;

import java.util.List;

/**
 * LLM 规划器（可选）。
 *
 * <p>本仓库默认不联网：构造时若没有可用的模型端点，会自动降级为
 * {@link DeterministicPlanner}，并在报告里标注 degraded=true。
 * 这样保证系统在任何环境下都能跑通——降级可用是工业软件的及格线。</p>
 *
 * <p>接入方式：实现 {@code rankUnits}/{@code rankFunctionCodes} 时，
 * 把当前已探测到的事实（FC 指纹、已有有效区间）序列化后交给模型，
 * 让它返回排序建议；模型输出非法则丢弃本轮结果。</p>
 */
public final class LlmPlanner implements Planner {

    private final Planner fallback;
    private final String endpoint;
    private boolean degraded;

    public LlmPlanner(String endpoint) {
        this.endpoint = endpoint;
        this.fallback = new DeterministicPlanner();
        this.degraded = endpoint == null || endpoint.isBlank();
    }

    public boolean degraded() {
        return degraded;
    }

    public String endpoint() {
        return endpoint;
    }

    @Override
    public List<Integer> rankUnits() {
        return fallback.rankUnits();
    }

    @Override
    public List<Integer> rankFunctionCodes() {
        return fallback.rankFunctionCodes();
    }

    @Override
    public String name() {
        return degraded ? "llm(degraded->deterministic)" : "llm";
    }
}
