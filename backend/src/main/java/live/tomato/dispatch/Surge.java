package live.tomato.dispatch;
public final class Surge {
    /** Waiting orders per free rider, clamped to [1, max]. */
    public static double multiplier(long waiting, long freeRiders, double max) {
        if (waiting <= 0) return 1;
        return Math.min(max, Math.max(1, (double) waiting / Math.max(1, freeRiders)));
    }
}
