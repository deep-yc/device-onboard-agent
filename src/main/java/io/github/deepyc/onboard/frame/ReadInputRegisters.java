package io.github.deepyc.onboard.frame;

/** FC04 读输入寄存器（只读）。 */
public record ReadInputRegisters(int unit, int addr, int qty) implements ModbusFrame {

    public ReadInputRegisters {
        Checks.range(unit, 1, 247, "unit");
        Checks.range(addr, 0, 65535, "addr");
        Checks.range(qty, 1, 125, "qty");
    }

    @Override
    public int fc() {
        return 4;
    }
}
