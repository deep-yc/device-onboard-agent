package io.github.deepyc.onboard.eval;

import io.github.deepyc.onboard.engine.ProbeEngine;
import io.github.deepyc.onboard.model.Point;
import io.github.deepyc.onboard.model.ProbeResult;
import io.github.deepyc.onboard.plan.DeterministicPlanner;
import io.github.deepyc.onboard.sim.Devices;
import io.github.deepyc.onboard.sim.Simulator;
import io.github.deepyc.onboard.transport.ModbusTcpTransport;

import java.util.List;

/** 调试：只探一台设备，打印识别出的每个点，用于定位对齐/类型问题。 */
public final class DebugOne {

    private DebugOne() {
    }

    public static void main(String[] args) throws Exception {
        String key = args.length > 0 ? args[0] : "M1-huawei-sun2000";
        try (Simulator sim = new Simulator()) {
            List<Devices.SimDevice> all = sim.startAll();
            Devices.SimDevice target = all.stream().filter(d -> d.key().equals(key)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("no such device: " + key));
            ProbeResult r;
            try (ModbusTcpTransport t = new ModbusTcpTransport("127.0.0.1", target.port(), 1000, 2000)) {
                io.github.deepyc.onboard.engine.ProbeCtx ctx =
                        new io.github.deepyc.onboard.engine.ProbeCtx(t, io.github.deepyc.onboard.model.Budget.defaults());
                ctx.unit(target.spec().unit());
                System.out.println("ranges fc3 [8000,8400] = "
                        + new io.github.deepyc.onboard.engine.AddressMapper(ctx).mapIn(3, 8000, 8400));            }
            try (ModbusTcpTransport t = new ModbusTcpTransport("127.0.0.1", target.port(), 1000, 2000)) {
                r = new ProbeEngine(new DeterministicPlanner(), 8500).run(t);
            }
            System.out.println("template=" + r.template() + " frames=" + r.frames());
            System.out.println("addr   fc type endian scale code");
            for (Point p : r.points()) {
                System.out.printf("%-6d %d  %-4s %-6s %.4f %s%n",
                        p.addr(), p.fc(), p.type(), p.endian(), p.scale(), p.code());
            }
            System.out.println("--- ground truth ---");
            for (Devices.SimDevice d : all) {
                if (!d.key().equals(key)) {
                    continue;
                }
                d.spec().regs().forEach(g -> System.out.printf("%-6d %d  %-4s %-6s %.4f %s%n",
                        g.addr(), g.fc(), g.type(), g.endian(), g.scale(), g.code()));
            }
        }
    }
}
