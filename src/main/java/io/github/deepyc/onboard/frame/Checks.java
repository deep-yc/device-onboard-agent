package io.github.deepyc.onboard.frame;

/** 参数校验辅助，构造非法帧时直接抛异常而不是发出去再说。 */
final class Checks {

    private Checks() {
    }

    static void range(int v, int min, int max, String name) {
        if (v < min || v > max) {
            throw new IllegalArgumentException(name + "=" + v + " 超出允许范围 [" + min + ", " + max + "]");
        }
    }
}
