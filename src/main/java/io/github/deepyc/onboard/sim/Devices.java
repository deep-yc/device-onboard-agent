package io.github.deepyc.onboard.sim;

import io.github.deepyc.onboard.frame.Endian;
import io.github.deepyc.onboard.model.RawType;

import java.util.ArrayList;
import java.util.List;

/**
 * 模拟设备集合。
 *
 * <p>分两类：</p>
 * <ul>
 *   <li><b>手册设备</b>：寄存器地址、数据类型、系数全部照厂商公开手册实现，用于证明通用性；</li>
 *   <li><b>边界设备</b>：刻意构造的极端用例（全零陷阱、非默认从站、地址偏移、FC04-only、空洞布局），
 *       用于证明鲁棒性。</li>
 * </ul>
 */
public final class Devices {

    private Devices() {
    }

    /**
     * @param key      设备短码
     * @param template 期望的模板名（评测标准答案）
     * @param source   来源：厂商手册 / 合成边界用例
     */
    public record SimDevice(String key, String template, String source, DeviceSpec spec, int port) {
    }

    public static final int BASE_PORT = 15021;
    public static final int OFFLINE_PORT = BASE_PORT + 10;

    public static List<SimDevice> all() {
        List<SimDevice> list = new ArrayList<>();

        // ────────────────────────────────────────────────────────────
        // D9 正泰 DTSU666 三相电子式电能表（手册设备）
        // 来源：正泰 DTSU666/DSSU666 Modbus 通讯协议，参数地址 2000H 起
        // 说明：手册标注「单精度浮点、2 字」，地址与系数照抄；
        //      字节序手册未显式标注，本实现按高字在前（ABCD）。
        // ────────────────────────────────────────────────────────────
        DeviceSpec dtsu = new DeviceSpec("正泰 DTSU666", 1)
                .valid(3, 0, 52)          // 0000H~0034H 配置区
                .valid(3, 4126, 4184)     // 101EH~1058H 电能量
                .valid(3, 8192, 8274)     // 2000H~2052H 测量区
                .reg(3, 0, RawType.S16, Endian.AB, 1, "REV", "", 100, 0, 1)
                .reg(3, 44, RawType.S16, Endian.AB, 1, "Protocol", "", 2, 0, 1)
                .reg(3, 45, RawType.S16, Endian.AB, 1, "Baud", "", 3, 0, 1)
                .reg(3, 46, RawType.S16, Endian.AB, 1, "Addr", "", 1, 0, 1)
                .reg(3, 8192, RawType.F32, Endian.ABCD, 0.1, "Uab", "V", 380.1, 0.5, 30_000)
                .reg(3, 8194, RawType.F32, Endian.ABCD, 0.1, "Ubc", "V", 379.8, 0.5, 30_000)
                .reg(3, 8196, RawType.F32, Endian.ABCD, 0.1, "Uca", "V", 380.4, 0.5, 30_000)
                .reg(3, 8198, RawType.F32, Endian.ABCD, 0.1, "Ua", "V", 219.7, 0.4, 30_000)
                .reg(3, 8200, RawType.F32, Endian.ABCD, 0.1, "Ub", "V", 219.9, 0.4, 30_000)
                .reg(3, 8202, RawType.F32, Endian.ABCD, 0.1, "Uc", "V", 220.3, 0.4, 30_000)
                .reg(3, 8204, RawType.F32, Endian.ABCD, 0.001, "Ia", "A", 5.12, 0.05, 20_000)
                .reg(3, 8206, RawType.F32, Endian.ABCD, 0.001, "Ib", "A", 5.08, 0.05, 20_000)
                .reg(3, 8208, RawType.F32, Endian.ABCD, 0.001, "Ic", "A", 5.15, 0.05, 20_000)
                .reg(3, 8210, RawType.F32, Endian.ABCD, 0.1, "Pt", "W", 3300, 30, 40_000)
                .reg(3, 8218, RawType.F32, Endian.ABCD, 0.1, "Qt", "var", 800, 10, 40_000)
                .reg(3, 8234, RawType.F32, Endian.ABCD, 1, "PFt", "", 0.95, 0.01, 40_000)
                .reg(3, 8260, RawType.F32, Endian.ABCD, 0.01, "Freq", "Hz", 50.0, 0.02, 25_000)
                .reg(3, 4126, RawType.F32, Endian.ABCD, 1, "ImpEp", "kWh", 12345.6, 1.5, 600_000);
        list.add(new SimDevice("D9-dtsu666", "三相多功能电表",
                "正泰 DTSU666 手册", dtsu, BASE_PORT + 8));

        // D1 通用三相电表（合成）：f32 全大端
        DeviceSpec meter = new DeviceSpec("三相多功能电表", 1)
                .valid(3, 0, 79)
                .reg(3, 0, RawType.F32, Endian.ABCD, 1, "Ua", "V", 220.5, 0.6, 30_000)
                .reg(3, 2, RawType.F32, Endian.ABCD, 1, "Ub", "V", 219.8, 0.6, 30_000)
                .reg(3, 4, RawType.F32, Endian.ABCD, 1, "Uc", "V", 221.2, 0.6, 30_000)
                .reg(3, 6, RawType.F32, Endian.ABCD, 1, "Ia", "A", 5.10, 0.08, 20_000)
                .reg(3, 8, RawType.F32, Endian.ABCD, 1, "Ib", "A", 5.05, 0.08, 20_000)
                .reg(3, 10, RawType.F32, Endian.ABCD, 1, "Ic", "A", 5.12, 0.08, 20_000)
                .reg(3, 12, RawType.F32, Endian.ABCD, 1, "P", "kW", 3300, 30, 40_000)
                .reg(3, 14, RawType.F32, Endian.ABCD, 1, "PF", "", 0.95, 0.01, 40_000)
                .reg(3, 16, RawType.F32, Endian.ABCD, 1, "Freq", "Hz", 50.0, 0.02, 25_000)
                .reg(3, 18, RawType.F32, Endian.ABCD, 1, "Ep", "kWh", 12345, 1.5, 600_000);
        list.add(new SimDevice("D1-meter", "三相多功能电表", "合成：标准布局", meter, BASE_PORT));

        // D2 温控器（合成）：FC03 + FC01，s16 字节交换，系数 0.1
        DeviceSpec thermostat = new DeviceSpec("温控器", 1)
                .valid(3, 0, 9)
                .valid(1, 0, 7)
                .reg(3, 0, RawType.S16, Endian.BA, 0.1, "Temp", "°C", 25.3, 0.4, 60_000)
                .reg(3, 1, RawType.S16, Endian.AB, 0.1, "Setpoint", "°C", 26.0, 0.0, 60_000)
                .reg(3, 2, RawType.U16, Endian.AB, 0.1, "Humidity", "%RH", 55.0, 1.2, 90_000)
                .coil(1, 0, "Relay1", t -> (t / 10_000) % 2 == 0)
                .coil(1, 1, "Relay2", t -> (t / 15_000) % 2 == 0);
        list.add(new SimDevice("D2-thermostat", "温控器", "合成：多 FC + 字节交换", thermostat, BASE_PORT + 1));

        // D3 光伏逆变器（合成）：只有 FC04，地址 3000 起，u16 与 s32 混布
        DeviceSpec inverter = new DeviceSpec("光伏逆变器", 1)
                .valid(4, 3000, 3099)
                .reg(4, 3000, RawType.U16, Endian.AB, 0.1, "DC_V", "V", 650.0, 3.0, 20_000)
                .reg(4, 3001, RawType.U16, Endian.AB, 0.1, "DC_I", "A", 12.0, 0.2, 20_000)
                .reg(4, 3010, RawType.S32, Endian.ABCD, 1, "AC_P", "W", 8000, 50, 30_000)
                .reg(4, 3012, RawType.U16, Endian.AB, 0.1, "AC_V", "V", 230.0, 0.5, 20_000)
                .reg(4, 3013, RawType.S16, Endian.BA, 0.1, "Temp", "°C", 45.0, 0.3, 45_000);
        list.add(new SimDevice("D3-inverter", "光伏逆变器", "合成：混合类型", inverter, BASE_PORT + 2));

        // D4 通用 PLC（合成）：无模板，地址有空洞
        DeviceSpec plc = new DeviceSpec("通用 PLC", 1)
                .valid(3, 100, 149)
                .valid(3, 200, 219)
                .reg(3, 100, RawType.U16, Endian.AB, 1, "R100", "", 1234, 3, 30_000)
                .reg(3, 101, RawType.U16, Endian.AB, 1, "R101", "", 567, 2, 30_000)
                .reg(3, 105, RawType.U16, Endian.AB, 1, "R105", "", 88, 1, 30_000)
                .reg(3, 110, RawType.U16, Endian.AB, 1, "R110", "", 4321, 5, 30_000)
                .reg(3, 200, RawType.U16, Endian.AB, 1, "R200", "", 77, 1, 30_000)
                .reg(3, 205, RawType.U16, Endian.AB, 1, "R205", "", 999, 2, 30_000);
        list.add(new SimDevice("D4-plc", "通用 PLC", "合成：空洞布局", plc, BASE_PORT + 3));

        // D5 电表变体（合成）：地址整体 +100
        DeviceSpec meter2 = new DeviceSpec("三相多功能电表(偏移)", 1)
                .valid(3, 100, 179)
                .reg(3, 100, RawType.F32, Endian.ABCD, 1, "Ua", "V", 221.0, 0.6, 30_000)
                .reg(3, 102, RawType.F32, Endian.ABCD, 1, "Ub", "V", 220.2, 0.6, 30_000)
                .reg(3, 104, RawType.F32, Endian.ABCD, 1, "Uc", "V", 220.8, 0.6, 30_000)
                .reg(3, 106, RawType.F32, Endian.ABCD, 1, "Ia", "A", 4.9, 0.08, 20_000)
                .reg(3, 108, RawType.F32, Endian.ABCD, 1, "Ib", "A", 5.0, 0.08, 20_000)
                .reg(3, 110, RawType.F32, Endian.ABCD, 1, "Ic", "A", 5.05, 0.08, 20_000)
                .reg(3, 112, RawType.F32, Endian.ABCD, 1, "P", "kW", 3250, 30, 40_000);
        list.add(new SimDevice("D5-meter-offset", "三相多功能电表", "合成：地址偏移", meter2, BASE_PORT + 4));

        // D6 只有 FC04 的传感器（合成）
        DeviceSpec sensor = new DeviceSpec("输入寄存器传感器", 1)
                .valid(4, 0, 29)
                .reg(4, 0, RawType.U16, Endian.AB, 1, "Level", "mm", 512, 2, 25_000)
                .reg(4, 1, RawType.U16, Endian.AB, 1, "Pressure", "kPa", 101, 1, 35_000)
                .reg(4, 2, RawType.U16, Endian.AB, 1, "Flow", "L/min", 33, 1, 45_000);
        list.add(new SimDevice("D6-fc04", "输入寄存器传感器", "合成：仅 FC04", sensor, BASE_PORT + 5));

        // D7 全零陷阱（合成）：前 20 个寄存器有数据，之后全 0 且不报异常
        DeviceSpec trap = new DeviceSpec("全零陷阱设备", 1)
                .valid(3, 0, 79)
                .zeroRange(3, 20, 79)
                .reg(3, 0, RawType.F32, Endian.ABCD, 1, "Ua", "V", 219.6, 0.5, 30_000)
                .reg(3, 2, RawType.F32, Endian.ABCD, 1, "Ub", "V", 219.9, 0.5, 30_000)
                .reg(3, 4, RawType.F32, Endian.ABCD, 1, "Uc", "V", 220.3, 0.5, 30_000)
                .reg(3, 6, RawType.F32, Endian.ABCD, 1, "Ia", "A", 6.1, 0.1, 20_000);
        list.add(new SimDevice("D7-zerotrap", "三相多功能电表", "合成：全零陷阱", trap, BASE_PORT + 6));

        // D8 非默认从站（合成）：从站号 7
        DeviceSpec odd = new DeviceSpec("非默认从站设备", 7)
                .valid(3, 0, 39)
                .reg(3, 0, RawType.U16, Endian.AB, 1, "V1", "", 220, 1, 30_000)
                .reg(3, 1, RawType.U16, Endian.AB, 1, "V2", "", 1, 0, 30_000)
                .reg(3, 2, RawType.U16, Endian.AB, 1, "V3", "", 50, 0, 30_000);
        list.add(new SimDevice("D8-unit7", "通用 PLC", "合成：非默认从站", odd, BASE_PORT + 7));

        // ────────────────────────────────────────────────────────────
        // D10 安科瑞 ACR 系列网络多功能电力仪表（手册设备）
        // 来源：ACR 系列安装使用说明书 6.4 通讯地址表（PDF 第 24–27 页）
        // 特点：全部 16 位 word，比例因子运行时可变（DPT/DCT/DPQ 存寄存器）
        //       本机取 DPT=5（×10）、DCT=2（×0.01）、DPQ=4（×1）
        // ────────────────────────────────────────────────────────────
        DeviceSpec acr = new DeviceSpec("安科瑞 ACR", 1)
                .valid(3, 0, 113)          // 0000H~0071H 配置区 + 测量区 + 电能
                .valid(3, 143, 238)        // 008FH~00EEH 事件记录（全 0）
                .valid(3, 242, 242)        // 00F2H 中性线电流
                .reg(3, 3, RawType.U16, Endian.AB, 1, "PT", "", 110, 0, 1)
                .reg(3, 4, RawType.U16, Endian.AB, 1, "CT", "", 120, 0, 1)
                .reg(3, 0x22, RawType.U16, Endian.AB, 1, "DIO", "", 0x0100, 0, 1)
                .reg(3, 0x23, RawType.U16, Endian.AB, 1, "DPT_DCT", "", 0x0502, 0, 1)
                .reg(3, 0x24, RawType.U16, Endian.AB, 1, "DPQ_SIGN", "", 0x0400, 0, 1)
                .reg(3, 0x25, RawType.U16, Endian.AB, 0.1, "UA", "V", 219.8, 0.4, 30_000)
                .reg(3, 0x26, RawType.U16, Endian.AB, 0.1, "UB", "V", 220.1, 0.4, 30_000)
                .reg(3, 0x27, RawType.U16, Endian.AB, 0.1, "UC", "V", 220.3, 0.4, 30_000)
                .reg(3, 0x28, RawType.U16, Endian.AB, 0.1, "UAB", "V", 380.5, 0.5, 30_000)
                .reg(3, 0x29, RawType.U16, Endian.AB, 0.1, "UBC", "V", 380.2, 0.5, 30_000)
                .reg(3, 0x2A, RawType.U16, Endian.AB, 0.1, "UAC", "V", 380.9, 0.5, 30_000)
                .reg(3, 0x2B, RawType.U16, Endian.AB, 0.01, "IA", "A", 5.12, 0.05, 20_000)
                .reg(3, 0x2C, RawType.U16, Endian.AB, 0.01, "IB", "A", 5.08, 0.05, 20_000)
                .reg(3, 0x2D, RawType.U16, Endian.AB, 0.01, "IC", "A", 5.15, 0.05, 20_000)
                .reg(3, 0x2E, RawType.U16, Endian.AB, 1, "PA", "W", 1100, 10, 40_000)
                .reg(3, 0x2F, RawType.U16, Endian.AB, 1, "PB", "W", 1102, 10, 40_000)
                .reg(3, 0x30, RawType.U16, Endian.AB, 1, "PC", "W", 1105, 10, 40_000)
                .reg(3, 0x31, RawType.U16, Endian.AB, 1, "PT", "W", 3307, 30, 40_000)
                .reg(3, 0x32, RawType.U16, Endian.AB, 1, "QA", "var", 260, 5, 40_000)
                .reg(3, 0x35, RawType.U16, Endian.AB, 1, "QT", "var", 787, 10, 40_000)
                .reg(3, 0x39, RawType.U16, Endian.AB, 0.001, "PFT", "", 0.95, 0.01, 40_000)
                .reg(3, 0x3D, RawType.U16, Endian.AB, 1, "ST", "VA", 3450, 30, 40_000)
                .reg(3, 0x3E, RawType.U16, Endian.AB, 0.01, "FREQ", "Hz", 50.0, 0.02, 25_000)
                .reg(3, 0x3F, RawType.U32, Endian.ABCD, 1, "EP_ABS", "kWh", 123456, 1, 600_000)
                .reg(3, 0x47, RawType.F32, Endian.ABCD, 1, "EP_ABS_P", "kWh", 123456.0, 1.0, 600_000);
        list.add(new SimDevice("D10-acrel-acr", "三相多功能电表",
                "安科瑞 ACR 手册", acr, BASE_PORT + 9));

        return list;
    }
}
