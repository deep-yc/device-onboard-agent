package io.github.deepyc.onboard.frame;

/**
 * Modbus 请求帧。
 *
 * <p><b>这是一个 sealed 接口，permits 里只有四个「读」实现。</b>
 * 写帧类型在代码里根本不存在，因此任何试图写设备的代码都编译不过——
 * 「不会写坏设备」由类型系统保证，而不是靠代码评审或运行时检查。</p>
 */
public sealed interface ModbusFrame
        permits ReadCoils, ReadDiscreteInputs, ReadHoldingRegisters, ReadInputRegisters {

    int unit();

    int fc();

    int addr();

    int qty();
}
