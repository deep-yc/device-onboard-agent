package io.github.deepyc.onboard.sim;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 一个最小可用的 Modbus TCP 从站。
 *
 * <p>只支持 FC01/02/03/04，且<b>遇到任何写功能码都返回异常 0x01</b>——
 * 模拟真实设备对写操作的拒绝。</p>
 */
public final class ModbusSlave implements AutoCloseable {

    private final ServerSocket server;
    private final DeviceSpec spec;
    private final Thread acceptor;
    private final AtomicInteger requests = new AtomicInteger();
    /** 用请求序号当时间轴：保证同一探测序列每次跑出的数据完全一致，评测可复现。 */
    private final java.util.concurrent.atomic.AtomicLong tickMs =
            new java.util.concurrent.atomic.AtomicLong();
    private volatile boolean running = true;

    /** 把采样序号归零：让"重置后再评测"得到与冷启动完全相同的数据。 */
    public void resetTick() {
        tickMs.set(0);
        requests.set(0);
    }

    public ModbusSlave(int port, DeviceSpec spec) throws IOException {
        this.spec = spec;
        this.server = new ServerSocket(port);
        this.acceptor = new Thread(this::acceptLoop, "slave-" + spec.name() + "-" + port);
        this.acceptor.setDaemon(true);
    }

    public int port() {
        return server.getLocalPort();
    }

    public int requests() {
        return requests.get();
    }

    public void start() {
        acceptor.start();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket s = server.accept();
                Thread t = new Thread(() -> serve(s), "conn-" + s.getRemoteSocketAddress());
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (running) {
                    System.err.println("[sim] accept 失败: " + e.getMessage());
                }
            }
        }
    }

    private void serve(Socket s) {
        try (s) {
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            while (running) {
                byte[] head = readN(in, 6);
                if (head == null) {
                    return;
                }
                int len = ((head[4] & 0xFF) << 8) | (head[5] & 0xFF);
                byte[] body = readN(in, len);
                if (body == null) {
                    return;
                }
                requests.incrementAndGet();
                byte[] resp = handle(head, body);
                out.write(resp);
                out.flush();
            }
        } catch (IOException ignored) {
            // 客户端断开
        }
    }

    private byte[] handle(byte[] head, byte[] body) {
        int tid0 = head[0] & 0xFF, tid1 = head[1] & 0xFF;
        int unit = body[0] & 0xFF;
        int fc = body[1] & 0xFF;

        if (unit != spec.unit()) {
            return exception(tid0, tid1, unit, fc, 0x0B); // gateway target failed
        }
        if (fc != 1 && fc != 2 && fc != 3 && fc != 4) {
            return exception(tid0, tid1, unit, fc, 0x01);
        }
        // 未实现的功能码回 0x01（非法功能），这是 FC 指纹识别的依据
        if (!spec.supports(fc)) {
            return exception(tid0, tid1, unit, fc, 0x01);
        }

        int addr = ((body[2] & 0xFF) << 8) | (body[3] & 0xFF);
        int qty = ((body[4] & 0xFF) << 8) | (body[5] & 0xFF);
        long tick = tickMs.addAndGet(1500);

        byte[] data = (fc == 3 || fc == 4)
                ? spec.buildRegisters(fc, addr, qty, tick)
                : spec.buildBits(fc, addr, qty, tick);

        if (data == null) {
            return exception(tid0, tid1, unit, fc, 0x02);
        }
        return normal(tid0, tid1, unit, fc, data);
    }

    private static byte[] normal(int t0, int t1, int unit, int fc, byte[] data) {
        byte[] r = new byte[9 + data.length];
        r[0] = (byte) t0;
        r[1] = (byte) t1;
        r[2] = 0;
        r[3] = 0;
        int len = 3 + data.length;
        r[4] = (byte) (len >>> 8);
        r[5] = (byte) len;
        r[6] = (byte) unit;
        r[7] = (byte) fc;
        r[8] = (byte) data.length;
        System.arraycopy(data, 0, r, 9, data.length);
        return r;
    }

    private static byte[] exception(int t0, int t1, int unit, int fc, int code) {
        return new byte[]{(byte) t0, (byte) t1, 0, 0, 0, 3, (byte) unit, (byte) (fc | 0x80), (byte) code};
    }

    private static byte[] readN(InputStream in, int n) throws IOException {
        byte[] b = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(b, off, n - off);
            if (r < 0) {
                return null;
            }
            off += r;
        }
        return b;
    }

    @Override
    public void close() {
        running = false;
        try {
            server.close();
        } catch (IOException ignored) {
            // ignore
        }
    }
}
