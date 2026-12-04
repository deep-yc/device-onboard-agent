package io.github.deepyc.onboard.web;

import io.github.deepyc.onboard.engine.ProbeEngine;
import io.github.deepyc.onboard.eval.Evaluator;
import io.github.deepyc.onboard.model.Point;
import io.github.deepyc.onboard.model.ProbeResult;
import io.github.deepyc.onboard.plan.DeterministicPlanner;
import io.github.deepyc.onboard.sim.Devices;
import io.github.deepyc.onboard.sim.Simulator;
import io.github.deepyc.onboard.transport.ModbusTcpTransport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * 本地 Web 界面。
 *
 * <p>只用 JDK 自带的 {@link HttpServer}，不引入任何第三方依赖——
 * 这和整个项目"零依赖可运行"的前提一致。</p>
 *
 * <p>启动时一次性拉起全部模拟从站，之后每个请求复用，避免每次点都重新 bind 端口。</p>
 */
public final class WebServer implements AutoCloseable {

    private static final int CEILING = 8500;

    private final Simulator simulator;
    private final List<Devices.SimDevice> devices;
    private final HttpServer server;

    public WebServer(int port) throws IOException {
        this.simulator = new Simulator();
        this.devices = simulator.startAll();
        try {
            this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        } catch (java.net.BindException e) {
            simulator.close();
            throw new IOException("端口 " + port + " 已被占用（可能已有一个实例在运行），换一个端口：run.cmd web 8081", e);
        }
        this.server.createContext("/", this::index);
        this.server.createContext("/api/devices", ex -> respond(ex, "application/json; charset=utf-8", devicesJson()));
        this.server.createContext("/api/eval", ex -> respond(ex, "application/json; charset=utf-8", evalJson()));
        this.server.createContext("/api/probe", ex -> respond(ex, "application/json; charset=utf-8", probeJson(query(ex, "key"))));
        this.server.createContext("/api/probe-real", ex -> respond(ex, "application/json; charset=utf-8",
                probeRealJson(query(ex, "host"), query(ex, "port"))));
        this.server.start();
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    @Override
    public void close() {
        server.stop(0);
        simulator.close();
    }

    // ── handlers ────────────────────────────────────────────────────────────

    private void index(HttpExchange ex) throws IOException {
        Path page = Path.of("web", "index.html");
        if (!Files.isRegularFile(page)) {
            respond(ex, "text/plain; charset=utf-8", "找不到 web/index.html，请在项目根目录启动。");
            return;
        }
        respond(ex, "text/html; charset=utf-8", Files.readString(page, StandardCharsets.UTF_8));
    }

    private String devicesJson() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < devices.size(); i++) {
            Devices.SimDevice d = devices.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append('{')
                    .append("\"key\":").append(q(d.key())).append(',')
                    .append("\"template\":").append(q(d.template())).append(',')
                    .append("\"source\":").append(q(d.source())).append(',')
                    .append("\"port\":").append(d.port())
                    .append('}');
        }
        return sb.append(']').toString();
    }

    private String evalJson() {
        try {
            simulator.resetAll();
            List<Evaluator.Row> rows = Evaluator.run(devices, CEILING, true);
            StringBuilder sb = new StringBuilder("{\"rows\":[");
            int tplOk = 0;
            int gt = 0;
            int strict = 0;
            int loose = 0;
            int frames = 0;
            int base = 0;
            for (int i = 0; i < rows.size(); i++) {
                Evaluator.Row r = rows.get(i);
                if (i > 0) {
                    sb.append(',');
                }
                sb.append('{')
                        .append("\"device\":").append(q(r.device())).append(',')
                        .append("\"source\":").append(q(r.source())).append(',')
                        .append("\"expect\":").append(q(r.expect())).append(',')
                        .append("\"actual\":").append(q(r.actual())).append(',')
                        .append("\"templateOk\":").append(r.templateOk()).append(',')
                        .append("\"gt\":").append(r.gt()).append(',')
                        .append("\"found\":").append(r.found()).append(',')
                        .append("\"strict\":").append(r.strictOk()).append(',')
                        .append("\"loose\":").append(r.looseOk()).append(',')
                        .append("\"frames\":").append(r.frames()).append(',')
                        .append("\"baseFrames\":").append(r.baseFrames()).append(',')
                        .append("\"ms\":").append(r.ms())
                        .append('}');
                if (r.templateOk()) {
                    tplOk++;
                }
                gt += r.gt();
                strict += r.strictOk();
                loose += r.looseOk();
                frames += r.frames();
                base += r.baseFrames();
            }
            sb.append("],\"summary\":{")
                    .append("\"total\":").append(rows.size()).append(',')
                    .append("\"tplOk\":").append(tplOk).append(',')
                    .append("\"gt\":").append(gt).append(',')
                    .append("\"strict\":").append(strict).append(',')
                    .append("\"loose\":").append(loose).append(',')
                    .append("\"frames\":").append(frames).append(',')
                    .append("\"baseFrames\":").append(base)
                    .append("}}");
            return sb.toString();
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }

    private String probeJson(String key) {
        if (key == null || key.isBlank()) {
            return error("缺少参数 key");
        }
        Devices.SimDevice d = devices.stream().filter(x -> x.key().equals(key)).findFirst().orElse(null);
        if (d == null) {
            return error("没有这台设备: " + key);
        }
        try (ModbusTcpTransport t = new ModbusTcpTransport("127.0.0.1", d.port(), 1000, 2000)) {
            ProbeResult r = new ProbeEngine(new DeterministicPlanner(), CEILING).run(t);
            return resultJson(r, d.source());
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }

    private String probeRealJson(String host, String port) {
        if (host == null || host.isBlank()) {
            return error("缺少 host");
        }
        int p;
        try {
            p = port == null || port.isBlank() ? 502 : Integer.parseInt(port);
        } catch (NumberFormatException e) {
            return error("端口不是数字: " + port);
        }
        try (ModbusTcpTransport t = new ModbusTcpTransport(host, p, 2000, 3000)) {
            ProbeResult r = new ProbeEngine(new DeterministicPlanner(), CEILING).run(t);
            return resultJson(r, "真机 " + host + ":" + p);
        } catch (RuntimeException e) {
            return error("探测失败: " + e.getMessage());
        }
    }

    private static String resultJson(ProbeResult r, String source) {
        StringBuilder sb = new StringBuilder("{")
                .append("\"status\":").append(q(r.status())).append(',')
                .append("\"template\":").append(q(r.template())).append(',')
                .append("\"source\":").append(q(source)).append(',')
                .append("\"frames\":").append(r.frames()).append(',')
                .append("\"ms\":").append(r.elapsedMs()).append(',')
                .append("\"points\":[");
        List<Point> pts = r.points();
        for (int i = 0; i < pts.size(); i++) {
            Point p = pts.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append('{')
                    .append("\"code\":").append(q(p.code())).append(',')
                    .append("\"addr\":").append(p.addr()).append(',')
                    .append("\"fc\":").append(p.fc()).append(',')
                    .append("\"type\":").append(q(String.valueOf(p.type()))).append(',')
                    .append("\"endian\":").append(q(String.valueOf(p.endian()))).append(',')
                    .append("\"scale\":").append(String.format(Locale.ROOT, "%.4f", p.scale())).append(',')
                    .append("\"unit\":").append(q(p.unit()))
                    .append('}');
        }
        return sb.append("]}").toString();
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private static String query(HttpExchange ex, String name) {
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) {
            return null;
        }
        for (String pair : q.split("&")) {
            int i = pair.indexOf('=');
            if (i > 0 && pair.substring(0, i).equals(name)) {
                return java.net.URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static void respond(HttpExchange ex, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String error(String msg) {
        return "{\"error\":" + q(msg == null ? "unknown" : msg) + "}";
    }

    private static String q(String s) {
        if (s == null) {
            return "\"\"";
        }
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
