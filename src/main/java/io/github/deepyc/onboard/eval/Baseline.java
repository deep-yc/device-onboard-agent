package io.github.deepyc.onboard.eval;

import io.github.deepyc.onboard.frame.ReadHoldingRegisters;
import io.github.deepyc.onboard.frame.Response;
import io.github.deepyc.onboard.transport.ModbusTcpTransport;

import java.util.ArrayList;
import java.util.List;

/**
 * 对照基线：逐地址枚举。
 *
 * <p>关闭响应缓存，真实发送每一帧——这个数字是测出来的，不是估的。</p>
 */
public final class Baseline {

    public record Out(int unit, List<Integer> fcs, int frames, long ms) {
    }

    private Baseline() {
    }

    public static Out run(String host, int port, int ceiling) {
        long t0 = System.currentTimeMillis();
        try (ModbusTcpTransport t = new ModbusTcpTransport(host, port, 1000, 2000, false)) {
            int unit = -1;
            for (int u = 1; u <= 16; u++) {
                try {
                    Response r = t.exchange(new ReadHoldingRegisters(u, 0, 1));
                    if (r.exceptionCode() == null || r.exceptionCode() != 0x0B) {
                        unit = u;
                        break;
                    }
                } catch (RuntimeException e) {
                    // 继续
                }
            }
            if (unit < 0) {
                return new Out(-1, List.of(), t.framesSent(), System.currentTimeMillis() - t0);
            }
            List<Integer> fcs = new ArrayList<>();
            for (int fc : new int[]{3, 4}) {
                Response probe = fc == 3
                        ? t.exchange(new ReadHoldingRegisters(unit, 0, 1))
                        : t.exchange(new io.github.deepyc.onboard.frame.ReadInputRegisters(unit, 0, 1));
                boolean supported = probe.exceptionCode() == null || probe.exceptionCode() != 1;
                if (!supported) {
                    continue;
                }
                fcs.add(fc);
                for (int addr = 0; addr <= ceiling; addr++) {
                    try {
                        if (fc == 3) {
                            t.exchange(new ReadHoldingRegisters(unit, addr, 1));
                        } else {
                            t.exchange(new io.github.deepyc.onboard.frame.ReadInputRegisters(unit, addr, 1));
                        }
                    } catch (RuntimeException e) {
                        break;
                    }
                }
            }
            return new Out(unit, fcs, t.framesSent(), System.currentTimeMillis() - t0);
        }
    }
}
