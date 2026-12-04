package io.github.deepyc.onboard.transport;

import io.github.deepyc.onboard.frame.MbapCodec;
import io.github.deepyc.onboard.frame.ModbusFrame;
import io.github.deepyc.onboard.frame.Response;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Modbus TCP 传输层（纯 JDK，无第三方依赖）。
 *
 * <p>内置两件事：
 * 1) 帧计数——预算与对照实验都靠它；
 * 2) 响应缓存——同一 (unit,fc,addr,qty) 不会重复发帧，避免 Agent 打转。</p>
 */
public final class ModbusTcpTransport implements ModbusTransport {

    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;
    private final String peer;
    private final int timeoutMs;
    private final AtomicInteger tid = new AtomicInteger(1);
    private final AtomicInteger frames = new AtomicInteger();
    private final Map<String, Response> cache = new HashMap<>();

    private final boolean cacheEnabled;

    public ModbusTcpTransport(String host, int port, int connectTimeoutMs, int readTimeoutMs) {
        this(host, port, connectTimeoutMs, readTimeoutMs, true);
    }

    public ModbusTcpTransport(String host, int port, int connectTimeoutMs, int readTimeoutMs,
                              boolean cacheEnabled) {
        this.peer = host + ":" + port;
        this.timeoutMs = readTimeoutMs;
        this.cacheEnabled = cacheEnabled;
        try {
            this.socket = new Socket();
            this.socket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            this.socket.setSoTimeout(readTimeoutMs);
            this.socket.setTcpNoDelay(true);
            this.in = socket.getInputStream();
            this.out = socket.getOutputStream();
        } catch (IOException e) {
            throw new TransportException("无法连接 " + peer + "：" + e.getMessage(), e);
        }
    }

    @Override
    public Response exchange(ModbusFrame frame) {
        String key = frame.unit() + "|" + frame.fc() + "|" + frame.addr() + "|" + frame.qty();
        Response hit = cacheEnabled ? cache.get(key) : null;
        if (hit != null) {
            return hit;
        }
        try {
            int t = tid.getAndIncrement() & 0xFFFF;
            out.write(MbapCodec.encode(t, frame));
            out.flush();
            frames.incrementAndGet();
            Response resp = MbapCodec.read(in);
            if (cacheEnabled) {
                cache.put(key, resp);
            }
            return resp;
        } catch (IOException e) {
            throw new TransportException("发帧失败 " + key + "：" + e.getMessage(), e);
        }
    }

    @Override
    public int framesSent() {
        return frames.get();
    }

    @Override
    public void invalidateCache() {
        cache.clear();
    }

    @Override
    public String peer() {
        return peer;
    }

    public int timeoutMs() {
        return timeoutMs;
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // 关闭失败不影响调用方
        }
    }

    public static final class TransportException extends RuntimeException {
        public TransportException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
