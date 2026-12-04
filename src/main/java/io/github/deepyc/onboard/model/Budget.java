package io.github.deepyc.onboard.model;

/** 帧预算与轮次预算。 */
public final class Budget {

    private final int maxFrames;
    private final long maxWallMs;
    private final int maxTurns;
    private int frames;
    private int turns;
    private final long startNanos = System.nanoTime();

    public Budget(int maxFrames, long maxWallMs, int maxTurns) {
        this.maxFrames = maxFrames;
        this.maxWallMs = maxWallMs;
        this.maxTurns = maxTurns;
    }

    public static Budget defaults() {
        return new Budget(3000, 120_000, 40);
    }

    public void consumeFrame() {
        frames++;
    }

    public void consumeTurn() {
        turns++;
    }

    public boolean exhausted() {
        return frames >= maxFrames || turns >= maxTurns || elapsedMs() >= maxWallMs;
    }

    public boolean nearFrameLimit(double ratio) {
        return frames >= maxFrames * ratio;
    }

    public int frames() {
        return frames;
    }

    public int turns() {
        return turns;
    }

    public long elapsedMs() {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    public String summary() {
        return frames + "/" + maxFrames + " 帧, " + turns + "/" + maxTurns + " 轮, " + elapsedMs() + "ms";
    }
}
