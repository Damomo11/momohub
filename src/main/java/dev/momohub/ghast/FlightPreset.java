package dev.momohub.ghast;

/** The only flight profile. Never serialized and never populated from a packet. */
public final class FlightPreset {
    private FlightPreset() {}

    public static final double HORIZONTAL = 7.1;
    public static final double VERTICAL = 7.1;
    public static final boolean SPRINT = true;
    public static final double MULTIPLIER = 1.8;
    public static final double DAMPING = 1.00;
    public static final int WINDOW_MS = 300;
    public static final int MAX_TAP_HOLD_MS = 200;
    public static final boolean HINT = true;

    static final int TICKS_PER_SECOND = 20;
    static final double RETAIN = 0.8 * DAMPING;
    private static final double BASE_LIMIT = Math.hypot(HORIZONTAL, VERTICAL) / TICKS_PER_SECOND;

    public static double boost(boolean alwaysSprint, boolean sprintKey) {
        return SPRINT && (alwaysSprint || sprintKey) ? MULTIPLIER : 1.0;
    }

    public static double limit(boolean alwaysSprint, boolean sprintKey) {
        return BASE_LIMIT * boost(alwaysSprint, sprintKey);
    }

    /** At most one extra tick's squared movement, even with an untrusted client. */
    public static double allowance(double reported) {
        if (!Double.isFinite(reported) || reported <= 0) return 0;
        double speed = Math.min(reported, limit(true, false));
        return speed * speed;
    }
}
