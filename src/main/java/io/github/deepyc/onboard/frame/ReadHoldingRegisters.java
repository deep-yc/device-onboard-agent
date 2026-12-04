package io.github.deepyc.onboard.frame;

/** FC03 读保持寄存器（只读）。 */
public record ReadHoldingRegisters(int unit, int addr, int qty) implements ModbusFrame {

    public ReadHoldingRegisters {
        Checks.range(unit, 1, 247, "unit");
        Checks.range(addr, 0, 65535, "addr");
        Checks.range(qty, 1, 125, "qty");
    }

    @Override
    public int fc() {
        return 3;
    }
}
