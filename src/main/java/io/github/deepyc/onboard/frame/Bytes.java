package io.github.deepyc.onboard.frame;

/**
 * 字节重排与数值编解码工具。
 * 统一约定：内存中先按「大端排列」组织，再根据 Endian 做一次重排。
 */
public final class Bytes {

    private Bytes() {
    }

    /** 把线序字节还原成大端序。 */
    public static byte[] toBigEndian(byte[] src, int offset, Endian endian) {
        int w = endian.width();
        byte[] be = new byte[w];
        switch (endian) {
            case AB, ABCD -> System.arraycopy(src, offset, be, 0, w);
            case BA -> {
                be[0] = src[offset + 1];
                be[1] = src[offset];
            }
            case BADC -> {
                be[0] = src[offset + 1];
                be[1] = src[offset];
                be[2] = src[offset + 3];
                be[3] = src[offset + 2];
            }
            case CDAB -> {
                be[0] = src[offset + 2];
                be[1] = src[offset + 3];
                be[2] = src[offset];
                be[3] = src[offset + 1];
            }
            case DCBA -> {
                be[0] = src[offset + 3];
                be[1] = src[offset + 2];
                be[2] = src[offset + 1];
                be[3] = src[offset];
            }
        }
        return be;
    }

    /** 把大端序字节按目标线序写出。 */
    public static void writeBigEndian(byte[] be, byte[] dst, int offset, Endian endian) {
        int w = endian.width();
        switch (endian) {
            case AB, ABCD -> System.arraycopy(be, 0, dst, offset, w);
            case BA -> {
                dst[offset] = be[1];
                dst[offset + 1] = be[0];
            }
            case BADC -> {
                dst[offset] = be[1];
                dst[offset + 1] = be[0];
                dst[offset + 2] = be[3];
                dst[offset + 3] = be[2];
            }
            case CDAB -> {
                dst[offset] = be[2];
                dst[offset + 1] = be[3];
                dst[offset + 2] = be[0];
                dst[offset + 3] = be[1];
            }
            case DCBA -> {
                dst[offset] = be[3];
                dst[offset + 1] = be[2];
                dst[offset + 2] = be[1];
                dst[offset + 3] = be[0];
            }
        }
    }

    public static long u16(byte[] src, int off, Endian e) {
        byte[] be = toBigEndian(src, off, e);
        return ((be[0] & 0xFFL) << 8) | (be[1] & 0xFFL);
    }

    public static int s16(byte[] src, int off, Endian e) {
        return (short) u16(src, off, e);
    }

    public static long u32(byte[] src, int off, Endian e) {
        byte[] be = toBigEndian(src, off, e);
        return ((be[0] & 0xFFL) << 24) | ((be[1] & 0xFFL) << 16)
                | ((be[2] & 0xFFL) << 8) | (be[3] & 0xFFL);
    }

    public static int s32(byte[] src, int off, Endian e) {
        return (int) u32(src, off, e);
    }

    public static float f32(byte[] src, int off, Endian e) {
        return Float.intBitsToFloat(s32(src, off, e));
    }

    public static byte[] bigEndian16(long v) {
        return new byte[]{(byte) (v >>> 8), (byte) v};
    }

    public static byte[] bigEndian32(long v) {
        return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v};
    }
}
