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
 *   <li><b>手册设备</b>：寄存器地址、数据类型、系数全部照厂商公开文档逐条录入，
 *       出处见 {@code docs/manuals/*.md}，用于证明通用性；</li>
 *   <li><b>边界设备</b>：刻意构造的极端用例（全零陷阱、FC04-only、非默认从站），
 *       用于证明鲁棒性。</li>
 * </ul>
 */
public final class Devices {

    private Devices() {
    }

    /**
     * @param key      设备短码
     * @param template 期望的模板名（评测标准答案）
     * @param source   来源：厂商文档 / 合成边界用例
     */
    public record SimDevice(String key, String template, String source, DeviceSpec spec, int port) {
    }

    public static final int BASE_PORT = 15021;
    public static final int OFFLINE_PORT = BASE_PORT + 10;

    public static List<SimDevice> all() {
        List<SimDevice> list = new ArrayList<>();

        // ────────────────────────────────────────────────────────────────────
        // [M1] 华为 SUN2000 光伏逆变器
        // 出处：docs/manuals/huawei-sun2000.md
        //      Solar Inverter Modbus Interface Definitions V3.0 (Issue 02, 2020-06-08) §3
        // 特点：STR 字符串寄存器 + U32/I32 跨双字 + 系数按点不同(10/100/1000)
        //       + 位域状态字 + 组串数由 30071 元数据决定
        // ────────────────────────────────────────────────────────────────────
        DeviceSpec sun2000 = new DeviceSpec("华为 SUN2000", 1)
                .valid(3, 30000, 30099)      // 信息区（含 30070–30081 的机型/功率字段）
                .valid(3, 32000, 32099)      // 状态与运行数据区
                // ── 信息区 ──
                .literal(3, 30000, "SUN2000-50KTL-M3")                  // 30000 机型 STR，15 寄存器
                .reg(3, 30070, RawType.U16, Endian.AB, 1, "ModelID", "", 0x0A, 0, 1)
                .reg(3, 30071, RawType.U16, Endian.AB, 1, "PvStrings", "", 4, 0, 1)      // 4 路组串
                .reg(3, 30072, RawType.U16, Endian.AB, 1, "MpptTrackers", "", 4, 0, 1)   // 4 路 MPPT
                .reg(3, 30073, RawType.U32, Endian.ABCD, 0.001, "RatedPower", "kW", 50.0, 0, 1)
                .reg(3, 30075, RawType.U32, Endian.ABCD, 0.001, "MaxActivePower", "kW", 55.0, 0, 1)
                .reg(3, 30079, RawType.S32, Endian.ABCD, 0.001, "MaxReactivePower", "kVar", 49.5, 0, 1)
                // ── 状态与告警（位域，按数值下发）──
                .reg(3, 32000, RawType.U16, Endian.AB, 1, "State1", "", 2, 0, 1)   // bit1=并网
                .reg(3, 32002, RawType.U16, Endian.AB, 1, "State2", "", 3, 0, 1)   // 未锁 + PV 已连接
                .reg(3, 32008, RawType.U16, Endian.AB, 1, "Alarm1", "", 0, 0, 1)   // 无告警
                .reg(3, 32009, RawType.U16, Endian.AB, 1, "Alarm2", "", 0, 0, 1)   // 文档 §3 表项 16
                .reg(3, 32010, RawType.U16, Endian.AB, 1, "Alarm3", "", 0, 0, 1)   // 文档 §3 表项 17
                // ── PV 组串：电压 32014+2n，电流 32015+2n，n=1..4 ──
                .reg(3, 32016, RawType.S16, Endian.AB, 0.1, "Pv1V", "V", 620.0, 8, 30_000)
                .reg(3, 32017, RawType.S16, Endian.AB, 0.01, "Pv1I", "A", 8.5, 0.2, 20_000)
                .reg(3, 32018, RawType.S16, Endian.AB, 0.1, "Pv2V", "V", 618.0, 8, 30_000)
                .reg(3, 32019, RawType.S16, Endian.AB, 0.01, "Pv2I", "A", 8.4, 0.2, 20_000)
                .reg(3, 32020, RawType.S16, Endian.AB, 0.1, "Pv3V", "V", 621.0, 8, 30_000)
                .reg(3, 32021, RawType.S16, Endian.AB, 0.01, "Pv3I", "A", 8.6, 0.2, 20_000)
                .reg(3, 32022, RawType.S16, Endian.AB, 0.1, "Pv4V", "V", 619.0, 8, 30_000)
                .reg(3, 32023, RawType.S16, Endian.AB, 0.01, "Pv4I", "A", 8.3, 0.2, 20_000)
                // ── 功率与电网 ──
                .reg(3, 32064, RawType.S32, Endian.ABCD, 0.001, "InputPower", "kW", 38.5, 1.5, 40_000)
                .reg(3, 32066, RawType.U16, Endian.AB, 0.1, "GridVoltage", "V", 400.0, 1.0, 30_000);
        list.add(new SimDevice("M1-huawei-sun2000", "光伏逆变器",
                "华为 SUN2000 接口定义 V3.0", sun2000, BASE_PORT));

        // ────────────────────────────────────────────────────────────────────
        // [M2] 正泰 DTSU666 / DSSU666 三相电子式电能表
        // 出处：docs/manuals/dtsu666.md（Modbus 通讯协议参数地址表）
        // 特点：全单精度浮点、ABCD、三段分离地址（0000H / 101EH / 2000H）
        //       参数区 0000H–0034H 可读写且永远有值，是"假数据区"陷阱
        // ────────────────────────────────────────────────────────────────────
        DeviceSpec dtsu666 = new DeviceSpec("正泰 DTSU666", 1)
                .valid(3, 0, 52)             // 0000H–0034H 键盘参数区
                .valid(3, 4126, 4184)        // 101EH–1058H 电能数据
                .valid(3, 8192, 8274)        // 2000H–2052H 二次侧电量数据
                // 参数区（可读写，但不是测量值）
                .reg(3, 0x00, RawType.S16, Endian.AB, 1, "Version", "", 0x0102, 0, 1)
                .reg(3, 0x2C, RawType.S16, Endian.AB, 1, "Protocol", "", 2, 0, 1)   // 2=Modbus
                .reg(3, 0x2D, RawType.S16, Endian.AB, 1, "Baud", "", 3, 0, 1)       // 3=9600
                .reg(3, 0x2E, RawType.S16, Endian.AB, 1, "Addr", "", 1, 0, 1)
                // 测量区：全 f32 / ABCD
                .reg(3, 0x2000, RawType.F32, Endian.ABCD, 0.1, "Uab", "V", 380.1, 0.5, 30_000)
                .reg(3, 0x2002, RawType.F32, Endian.ABCD, 0.1, "Ubc", "V", 379.8, 0.5, 30_000)
                .reg(3, 0x2004, RawType.F32, Endian.ABCD, 0.1, "Uca", "V", 380.4, 0.5, 30_000)
                .reg(3, 0x2006, RawType.F32, Endian.ABCD, 0.1, "Ua", "V", 219.7, 0.4, 30_000)
                .reg(3, 0x2008, RawType.F32, Endian.ABCD, 0.1, "Ub", "V", 219.9, 0.4, 30_000)
                .reg(3, 0x200A, RawType.F32, Endian.ABCD, 0.1, "Uc", "V", 220.3, 0.4, 30_000)
                .reg(3, 0x200C, RawType.F32, Endian.ABCD, 0.001, "Ia", "A", 5.12, 0.05, 20_000)
                .reg(3, 0x200E, RawType.F32, Endian.ABCD, 0.001, "Ib", "A", 5.08, 0.05, 20_000)
                .reg(3, 0x2010, RawType.F32, Endian.ABCD, 0.001, "Ic", "A", 5.15, 0.05, 20_000)
                .reg(3, 0x2012, RawType.F32, Endian.ABCD, 0.1, "Pt", "W", 3300, 30, 40_000)
                .reg(3, 0x2014, RawType.F32, Endian.ABCD, 0.1, "Pa", "W", 1100, 10, 40_000)
                .reg(3, 0x201A, RawType.F32, Endian.ABCD, 0.1, "Qt", "var", 800, 10, 40_000)
                .reg(3, 0x202A, RawType.F32, Endian.ABCD, 1, "PFt", "", 0.95, 0.01, 40_000)
                .reg(3, 0x2038, RawType.F32, Endian.ABCD, 1, "UWDa", "%", 2.1, 0.05, 60_000)
                .reg(3, 0x2044, RawType.F32, Endian.ABCD, 0.01, "Freq", "Hz", 50.0, 0.02, 25_000)
                .reg(3, 0x2050, RawType.F32, Endian.ABCD, 0.1, "DmPt", "W", 3100, 30, 60_000)
                // 电能区：全 f32 / ABCD
                .reg(3, 0x101E, RawType.F32, Endian.ABCD, 1, "ImpEp", "kWh", 12345.6, 0.5, 600_000)
                .reg(3, 0x1028, RawType.F32, Endian.ABCD, 1, "ExpEp", "kWh", 12.4, 0.2, 600_000)
                .reg(3, 0x1032, RawType.F32, Endian.ABCD, 1, "Q1Eq", "kvarh", 340.2, 0.3, 600_000);
        list.add(new SimDevice("M2-chint-dtsu666", "三相多功能电表",
                "正泰 DTSU666 通讯协议", dtsu666, BASE_PORT + 1));

        // ────────────────────────────────────────────────────────────────────
        // [M3] 安科瑞 ACR 系列网络多功能电力仪表
        // 出处：docs/manuals/acrel-acr.md（说明书第六章 通讯地址表）
        // 特点：全部 16 位 word，无一处浮点；工程量靠 0023H/0024H 的小数点位号运行时换算
        //       DP 约定：Val_s = Val_t / 10^DP（本机 DPT=1 → ×0.1，DCT=3 → ×0.001，DPQ=0 → ×1）
        //       本机 0023H = 0x0103（高字节 DPT=1，低字节 DCT=3），0024H = 0x0000（DPQ=0）
        // ────────────────────────────────────────────────────────────────────
        DeviceSpec acrel = new DeviceSpec("安科瑞 ACR", 1)
                .valid(3, 0, 66)             // 0000H–0042H 参数 + 测量 + 电度
                .valid(3, 10000, 10002)      // 预留区（仅用于验证扫描边界）
                // 参数区
                .reg(3, 0x03, RawType.U16, Endian.AB, 1, "PT", "", 110, 0, 1)
                .reg(3, 0x04, RawType.U16, Endian.AB, 1, "CT", "", 120, 0, 1)
                .reg(3, 0x22, RawType.U16, Endian.AB, 1, "DioState", "", 0x0100, 0, 1)
                .reg(3, 0x23, RawType.U16, Endian.AB, 1, "DpT_DcT", "", 0x0103, 0, 1)
                .reg(3, 0x24, RawType.U16, Endian.AB, 1, "DpQ_Sign", "", 0x0000, 0, 1)
                // 实时测量区：全 word
                .reg(3, 0x25, RawType.U16, Endian.AB, 0.1, "UA", "V", 219.8, 0.4, 30_000)
                .reg(3, 0x26, RawType.U16, Endian.AB, 0.1, "UB", "V", 220.1, 0.4, 30_000)
                .reg(3, 0x27, RawType.U16, Endian.AB, 0.1, "UC", "V", 220.3, 0.4, 30_000)
                .reg(3, 0x28, RawType.U16, Endian.AB, 0.1, "UAB", "V", 380.5, 0.5, 30_000)
                .reg(3, 0x29, RawType.U16, Endian.AB, 0.1, "UBC", "V", 380.2, 0.5, 30_000)
                .reg(3, 0x2A, RawType.U16, Endian.AB, 0.1, "UAC", "V", 380.9, 0.5, 30_000)
                .reg(3, 0x2B, RawType.U16, Endian.AB, 0.001, "IA", "A", 5.12, 0.05, 20_000)
                .reg(3, 0x2C, RawType.U16, Endian.AB, 0.001, "IB", "A", 5.08, 0.05, 20_000)
                .reg(3, 0x2D, RawType.U16, Endian.AB, 0.001, "IC", "A", 5.15, 0.05, 20_000)
                .reg(3, 0x2E, RawType.U16, Endian.AB, 1, "PA", "W", 1100, 10, 40_000)
                .reg(3, 0x2F, RawType.U16, Endian.AB, 1, "PB", "W", 1102, 10, 40_000)
                .reg(3, 0x30, RawType.U16, Endian.AB, 1, "PC", "W", 1105, 10, 40_000)
                .reg(3, 0x31, RawType.U16, Endian.AB, 1, "PTotal", "W", 3307, 30, 40_000)
                .reg(3, 0x32, RawType.U16, Endian.AB, 1, "QA", "var", 260, 5, 40_000)
                .reg(3, 0x35, RawType.U16, Endian.AB, 1, "QTotal", "var", 787, 10, 40_000)
                .reg(3, 0x36, RawType.U16, Endian.AB, 0.001, "PFA", "", 0.950, 0.01, 40_000)
                .reg(3, 0x39, RawType.U16, Endian.AB, 0.001, "PFTotal", "", 0.951, 0.01, 40_000)
                .reg(3, 0x3A, RawType.U16, Endian.AB, 1, "SA", "VA", 1150, 10, 40_000)
                .reg(3, 0x3D, RawType.U16, Endian.AB, 1, "STotal", "VA", 3450, 30, 40_000)
                .reg(3, 0x3E, RawType.U16, Endian.AB, 0.01, "Freq", "Hz", 50.00, 0.02, 25_000)
                // 电度区：唯一 32 位且是无符号整数（非浮点）
                .reg(3, 0x3F, RawType.U32, Endian.ABCD, 1, "AbsorbEp", "Wh", 1234567, 1, 600_000)
                .reg(3, 0x41, RawType.U32, Endian.ABCD, 1, "ReleaseEp", "Wh", 45678, 1, 600_000);
        list.add(new SimDevice("M3-acrel-acr", "三相多功能电表",
                "安科瑞 ACR 说明书", acrel, BASE_PORT + 2));

        // ────────────────────────────────────────────────────────────────────
        // [B1] 全零陷阱（合成）：有效区内部分地址返回全 0 而不报异常
        // ────────────────────────────────────────────────────────────────────
        DeviceSpec zeroTrap = new DeviceSpec("全零陷阱", 1)
                .valid(3, 0, 79)
                .zeroRange(3, 24, 79)
                .reg(3, 0x00, RawType.F32, Endian.ABCD, 0.1, "Ua", "V", 219.6, 0.5, 30_000)
                .reg(3, 0x02, RawType.F32, Endian.ABCD, 0.1, "Ub", "V", 219.9, 0.5, 30_000)
                .reg(3, 0x04, RawType.F32, Endian.ABCD, 0.1, "Uc", "V", 220.3, 0.5, 30_000)
                .reg(3, 0x06, RawType.F32, Endian.ABCD, 0.001, "Ia", "A", 6.1, 0.1, 20_000)
                .reg(3, 0x08, RawType.F32, Endian.ABCD, 0.1, "P", "W", 3300, 20, 40_000);
        list.add(new SimDevice("B1-zero-trap", "三相多功能电表",
                "合成：全零陷阱", zeroTrap, BASE_PORT + 3));

        // ────────────────────────────────────────────────────────────────────
        // [B2] 仅支持 FC04（合成）：验证功能码指纹
        // ────────────────────────────────────────────────────────────────────
        DeviceSpec fc04Only = new DeviceSpec("输入寄存器传感器", 1)
                .valid(4, 0, 29)
                .reg(4, 0, RawType.U16, Endian.AB, 0.1, "Level", "mm", 512.0, 2, 25_000)
                .reg(4, 1, RawType.U16, Endian.AB, 0.1, "Pressure", "kPa", 101.0, 1, 35_000)
                .reg(4, 2, RawType.U16, Endian.AB, 0.1, "Flow", "L/min", 33.0, 1, 45_000);
        list.add(new SimDevice("B2-fc04-only", "输入寄存器传感器",
                "合成：仅 FC04", fc04Only, BASE_PORT + 4));

        // ────────────────────────────────────────────────────────────────────
        // [B3] 非默认从站地址（合成）：验证从站扫描
        // ────────────────────────────────────────────────────────────────────
        DeviceSpec unit7 = new DeviceSpec("非默认从站", 7)
                .valid(3, 0, 39)
                .reg(3, 0, RawType.U16, Endian.AB, 0.1, "V1", "V", 220.0, 1, 30_000)
                .reg(3, 1, RawType.U16, Endian.AB, 0.01, "V2", "A", 1.5, 0, 30_000)
                .reg(3, 2, RawType.U16, Endian.AB, 0.01, "V3", "Hz", 50.0, 0, 30_000);
        list.add(new SimDevice("B3-unit-7", "通用 PLC",
                "合成：非默认从站", unit7, BASE_PORT + 5));

        return list;
    }
}
