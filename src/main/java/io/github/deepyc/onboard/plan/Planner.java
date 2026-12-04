package io.github.deepyc.onboard.plan;

import java.util.List;

/**
 * 规划器：只负责"下一步先探什么"的顺序，不接触发帧与解释。
 *
 * <p>这是把 LLM 放进系统里的正确位置——它是优化器，不是执行器。
 * 换掉规划器最多让帧数变差，不会让结果变错。</p>
 */
public interface Planner {

    List<Integer> rankUnits();

    List<Integer> rankFunctionCodes();

    String name();
}
