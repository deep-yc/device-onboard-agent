package io.github.deepyc.onboard.model;

import io.github.deepyc.onboard.frame.Endian;

/** 一个点的识别结果。 */
public record Point(
        String code,
        String name,
        int fc,
        int addr,
        RawType type,
        Endian endian,
        double scale,
        double offset,
        String unit,
        double confidence
) {

    /** 占用的寄存器/位个数。 */
    public int qty() {
        return (int) Math.ceil(type.width() / 2.0);
    }

    public String signature() {
        return fc + ":" + addr + ":" + type + ":" + endian;
    }
}
