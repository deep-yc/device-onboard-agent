package io.github.deepyc.onboard.sim;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 一键启动全部模拟从站。 */
public final class Simulator implements AutoCloseable {

    private final List<ModbusSlave> slaves = new ArrayList<>();

    public List<Devices.SimDevice> startAll() throws IOException {
        List<Devices.SimDevice> devices = Devices.all();
        for (Devices.SimDevice d : devices) {
            ModbusSlave slave = new ModbusSlave(d.port(), d.spec());
            slave.start();
            slaves.add(slave);
        }
        return devices;
    }

    public int running() {
        return slaves.size();
    }

    @Override
    public void close() {
        for (ModbusSlave s : slaves) {
            s.close();
        }
        slaves.clear();
    }
}
