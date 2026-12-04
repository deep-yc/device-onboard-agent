package io.github.deepyc.onboard;

import io.github.deepyc.onboard.engine.ProbeEngine;
import io.github.deepyc.onboard.eval.Evaluator;
import io.github.deepyc.onboard.model.ProbeResult;
import io.github.deepyc.onboard.plan.DeterministicPlanner;
import io.github.deepyc.onboard.sim.Devices;
import io.github.deepyc.onboard.sim.Simulator;
import io.github.deepyc.onboard.transport.ModbusTcpTransport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** 命令行入口。 */
public final class Main {

    /**
     * 地址扫描上限。
     * 取 8500 而不是 3200：正泰 DTSU666 的测量区在 0x2000(8192) 起，
     * 电能量在 0x101E(4126) 起——真实设备的寄存器地址普遍比"想象的高"。
     */
    private static final int CEILING = 8500;

    private static final String USAGE = """
            用法:
              java -cp out io.github.deepyc.onboard.Main sim               启动模拟器并逐一盲探 6 台设备
              java -cp out io.github.deepyc.onboard.Main eval              跑完整评测（含暴力枚举基线对照）
              java -cp out io.github.deepyc.onboard.Main web [port]        启动网页界面（默认 8080）
              java -cp out io.github.deepyc.onboard.Main probe <host> <port> [ceiling]
            """;

    public static void main(String[] args) throws Exception {
        String cmd = args.length == 0 ? "sim" : args[0];
        switch (cmd) {
            case "sim" -> sim(false);
            case "eval" -> sim(true);
            case "web" -> web(args);
            case "probe" -> probe(args);
            default -> System.out.println(USAGE);
        }
    }

    /** 启动本地网页界面。只用 JDK 自带 HttpServer，无第三方依赖。 */
    private static void web(String[] args) throws Exception {
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
        io.github.deepyc.onboard.web.WebServer server;
        try {
            server = new io.github.deepyc.onboard.web.WebServer(port);
        } catch (IOException | RuntimeException e) {
            System.out.println("[web] 启动失败：" + e.getMessage());
            System.out.println("      常见原因：已有一个实例在运行（模拟从站占用 15021–15026，或 HTTP 端口被占用）");
            System.out.println("      处理：先关掉旧实例；或换端口 —— run.cmd web 8081");
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));
        System.out.println("[web] 已启动: " + server.url());
        System.out.println("[web] 按 Ctrl+C 停止");
        new java.util.concurrent.CountDownLatch(1).await();
    }

    private static void sim(boolean withEval) throws Exception {
        Path out = Path.of("out");
        Files.createDirectories(out);
        try (Simulator simulator = new Simulator()) {
            List<Devices.SimDevice> devices = simulator.startAll();
            System.out.println("[sim] 已启动 " + devices.size() + " 台模拟从站\n");

            for (Devices.SimDevice d : devices) {
                ProbeResult r;
                try (ModbusTcpTransport t = new ModbusTcpTransport("127.0.0.1", d.port(), 1000, 2000)) {
                    r = new ProbeEngine(new DeterministicPlanner(), CEILING).run(t);
                } catch (RuntimeException e) {
                    System.out.printf(Locale.ROOT, "%-16s ERROR %s%n", d.key(), e.getMessage());
                    continue;
                }
                System.out.printf(Locale.ROOT, "%-16s %s%n", d.key(), r.brief());
                String id = d.key().toUpperCase(Locale.ROOT).replace('-', '_');
                Files.writeString(out.resolve(d.key() + ".points.json"),
                        r.pointTable().toJson(), StandardCharsets.UTF_8);
                Files.writeString(out.resolve(d.key() + ".points.sql"),
                        r.pointTable().toSql(id), StandardCharsets.UTF_8);
            }

            if (withEval) {
                simulator.resetAll();
                System.out.println("\n[eval] 与暴力枚举基线对照（枚举会真实发送每一帧）...");
                List<Evaluator.Row> rows = Evaluator.run(devices, CEILING, true);
                System.out.println();
                System.out.println(Evaluator.console(rows));
                String md = Evaluator.markdown(rows);
                System.out.println();
                System.out.println(md);
                Files.writeString(out.resolve("eval.md"), md, StandardCharsets.UTF_8);
                System.out.println("[eval] 结果已写入 out/eval.md");
            }
        }
    }

    private static void probe(String[] args) {
        if (args.length < 3) {
            System.out.println(USAGE);
            return;
        }
        String host = args[1];
        int port = Integer.parseInt(args[2]);
        int ceiling = args.length > 3 ? Integer.parseInt(args[3]) : CEILING;
        try (ModbusTcpTransport t = new ModbusTcpTransport(host, port, 2000, 3000)) {
            ProbeResult r = new ProbeEngine(new DeterministicPlanner(), ceiling).run(t);
            System.out.println(r.brief());
            System.out.println();
            System.out.println(r.pointTable().toJson());
        } catch (RuntimeException e) {
            System.out.println("探测失败: " + e.getMessage());
        }
    }
}
