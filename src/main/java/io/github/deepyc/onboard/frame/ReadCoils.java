package io.github.deepyc.onboard.frame;

/** FC01 读线圈（只读）。 */
public record ReadCoils(int unit, int addr, int qty) implements ModbusFrame {

    public ReadCoils {
        Checks.range(unit, 1, 247, "unit");
        Checks.range(addr, 0, 65535, "addr");
        Checks.range(qty, 1, 2000, "qty");
    }

    @Override
    public int fc() {
        return 1;
    }
}
