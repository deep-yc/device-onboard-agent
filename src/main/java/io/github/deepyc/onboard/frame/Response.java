package io.github.deepyc.onboard.frame;

/**
 * 响应。exceptionCode 为 null 表示正常响应。
 * 常见异常码：01 非法功能、02 非法数据地址、03 非法数据值、04 从站故障。
 */
public record Response(int unit, int fc, byte[] data, Integer exceptionCode, long elapsedMs) {

    public boolean ok() {
        return exceptionCode == null;
    }

    public String exceptionName() {
        if (exceptionCode == null) {
            return null;
        }
        return switch (exceptionCode) {
            case 1 -> "ILLEGAL_FUNCTION";
            case 2 -> "ILLEGAL_DATA_ADDRESS";
            case 3 -> "ILLEGAL_DATA_VALUE";
            case 4 -> "SERVER_DEVICE_FAILURE";
            default -> "UNKNOWN_" + exceptionCode;
        };
    }

    public String hex() {
        if (data == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(data.length * 3);
        for (byte b : data) {
            sb.append(String.format("%02X ", b));
        }
        return sb.toString().trim();
    }
}
