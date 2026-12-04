package io.github.deepyc.onboard.model;

import io.github.deepyc.onboard.frame.Bytes;
import io.github.deepyc.onboard.frame.Endian;

/** 寄存器原始数据类型。 */
public enum RawType {
    U16(2), S16(2), U32(4), S32(4), F32(4);

    private final int width;

    RawType(int width) {
        this.width = width;
    }

    public int width() {
        return width;
    }

    public double decode(byte[] buf, int offset, Endian endian) {
        return switch (this) {
            case U16 -> Bytes.u16(buf, offset, endian);
            case S16 -> Bytes.s16(buf, offset, endian);
            case U32 -> Bytes.u32(buf, offset, endian);
            case S32 -> Bytes.s32(buf, offset, endian);
            case F32 -> Bytes.f32(buf, offset, endian);
        };
    }

    public static RawType[] ofWidth(int width) {
        return switch (width) {
            case 2 -> new RawType[]{U16, S16};
            case 4 -> new RawType[]{U32, S32, F32};
            default -> throw new IllegalArgumentException("unsupported width " + width);
        };
    }
}
