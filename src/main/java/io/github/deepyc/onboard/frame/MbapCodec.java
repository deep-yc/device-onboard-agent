package io.github.deepyc.onboard.frame;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/** MBAP 编解码：7 字节头（tid/pid/len/unit）+ PDU。 */
public final class MbapCodec {

    private MbapCodec() {
    }

    /** 编码一个读请求（PDU 固定 5 字节：fc + addr + qty）。 */
    public static byte[] encode(int tid, ModbusFrame f) {
        byte[] buf = new byte[12];
        buf[0] = (byte) (tid >>> 8);
        buf[1] = (byte) tid;
        buf[2] = 0;
        buf[3] = 0;
        buf[4] = 0;
        buf[5] = 6;                      // unit(1) + fc(1) + addr(2) + qty(2)
        buf[6] = (byte) f.unit();
        buf[7] = (byte) f.fc();
        buf[8] = (byte) (f.addr() >>> 8);
        buf[9] = (byte) f.addr();
        buf[10] = (byte) (f.qty() >>> 8);
        buf[11] = (byte) f.qty();
        return buf;
    }

    /** 从流里读一个完整响应。 */
    public static Response read(InputStream in) throws IOException {
        long t0 = System.nanoTime();
        byte[] head = readFully(in, 6);
        int len = ((head[4] & 0xFF) << 8) | (head[5] & 0xFF);
        if (len < 2 || len > 260) {
            throw new IOException("非法 MBAP 长度字段: " + len);
        }
        byte[] body = readFully(in, len);
        int unit = body[0] & 0xFF;
        int fc = body[1] & 0xFF;
        long ms = (System.nanoTime() - t0) / 1_000_000;

        if ((fc & 0x80) != 0) {
            return new Response(unit, fc & 0x7F, new byte[0], body[2] & 0xFF, ms);
        }
        int byteCount = body[2] & 0xFF;
        byte[] data = new byte[byteCount];
        System.arraycopy(body, 3, data, 0, byteCount);
        return new Response(unit, fc, data, null, ms);
    }

    private static byte[] readFully(InputStream in, int n) throws IOException {
        byte[] b = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(b, off, n - off);
            if (r < 0) {
                throw new EOFException("连接被对端关闭");
            }
            off += r;
        }
        return b;
    }
}
