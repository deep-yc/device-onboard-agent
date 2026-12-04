package io.github.deepyc.onboard.transport;

import io.github.deepyc.onboard.frame.ModbusFrame;
import io.github.deepyc.onboard.frame.Response;

/**
 * 唯一的发帧出口。
 *
 * <p>入参类型是 {@link ModbusFrame}——而它只有四个读实现，
 * 因此本接口在物理上无法发出写帧。</p>
 */
public interface ModbusTransport extends AutoCloseable {

    Response exchange(ModbusFrame frame);

    /** 已发出的帧数，用于预算核算与对照实验。 */
    int framesSent();

    /** 清空响应缓存。类型推断需要两次"新鲜"采样来比较时间平滑度。 */
    void invalidateCache();

    String peer();

    @Override
    void close();
}
