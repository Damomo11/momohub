package dev.momohub.ghast;

import static dev.momohub.ghast.FlightPreset.*;

/** World-space blocks per tick. Positive strafe means left. Pitch is never sampled. */
public record FlightMotion(double x, double y, double z) {
    public static final FlightMotion ZERO = new FlightMotion(0, 0, 0);

    public FlightMotion step(double yaw, int forward, int left, int up,
                             boolean alwaysSprint, boolean sprintKey) {
        double angle = Math.toRadians(yaw);
        double sin = Math.sin(angle), cos = Math.cos(angle);
        double factor = boost(alwaysSprint, sprintKey) / TICKS_PER_SECOND;
        double horizontal = HORIZONTAL * factor / Math.max(1, Math.hypot(forward, left));
        return new FlightMotion(
            blend(x, (left * cos - forward * sin) * horizontal),
            blend(y, up * VERTICAL * factor),
            blend(z, (forward * cos + left * sin) * horizontal));
    }

    private static double blend(double old, double target) {
        double result = target + (old - target) * RETAIN;
        return target == 0 && Math.abs(result) < 0.0001 ? 0 : result;
    }
}
