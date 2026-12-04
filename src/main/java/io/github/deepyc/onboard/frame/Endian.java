package io.github.deepyc.onboard.frame;

/**
 * 字节序。只提供读取/写入的字节重排，不提供任何写帧能力。
 * AB    : 大端 16 位
 * BA    : 小端 16 位（字节交换）
 * ABCD  : 大端 32 位
 * CDAB  : 字交换（word swap）
 * BADC  : 字节交换（byte swap）
 * DCBA  : 全反（小端 32 位）
 */
public enum Endian {
    AB(2), BA(2), ABCD(4), CDAB(4), BADC(4), DCBA(4);

    private final int width;

    Endian(int width) {
        this.width = width;
    }

    public int width() {
        return width;
    }

    public static Endian[] forWidth(int width) {
        return switch (width) {
            case 2 -> new Endian[]{AB, BA};
            case 4 -> new Endian[]{ABCD, CDAB, BADC, DCBA};
            default -> throw new IllegalArgumentException("unsupported width " + width);
        };
    }
}
