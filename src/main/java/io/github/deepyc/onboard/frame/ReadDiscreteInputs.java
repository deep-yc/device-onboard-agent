package io.github.deepyc.onboard.frame;

/** FC02 读离散输入（只读）。 */
public record ReadDiscreteInputs(int unit, int addr, int qty) implements ModbusFrame {

    public ReadDiscreteInputs {
        Checks.range(unit, 1, 247, "unit");
        Checks.range(addr, 0, 65535, "addr");
        Checks.range(qty, 1, 2000, "qty");
    }

    @Override
    public int fc() {
        return 2;
    }
}
