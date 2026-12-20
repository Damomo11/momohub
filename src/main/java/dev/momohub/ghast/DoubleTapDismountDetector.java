package dev.momohub.ghast;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static dev.momohub.ghast.FlightPreset.*;

public final class DoubleTapDismountDetector {
    private enum Phase { IDLE, HELD, ARMED, WAIT_RELEASE }
    private Phase phase = Phase.IDLE;
    private long since;

    public void reset(boolean held) {
        phase = held ? Phase.WAIT_RELEASE : Phase.IDLE;
        since = 0;
    }

    /** Use the monotonic event time without rounding at the 100/200 ms boundaries. */
    public boolean update(boolean down, long nowNanos) {
        long elapsed = nowNanos - since;
        if (down) {
            if (phase == Phase.HELD || phase == Phase.WAIT_RELEASE) return false;
            if (phase == Phase.ARMED && elapsed >= 0 && elapsed <= MILLISECONDS.toNanos(WINDOW_MS)) {
                reset(true);
                return true;
            }
            phase = Phase.HELD;
            since = nowNanos;
        } else if (phase == Phase.HELD) {
            phase = elapsed >= 0 && elapsed <= MILLISECONDS.toNanos(MAX_TAP_HOLD_MS)
                ? Phase.ARMED : Phase.IDLE;
            since = nowNanos;
        } else if (phase == Phase.WAIT_RELEASE || (phase == Phase.ARMED && elapsed > MILLISECONDS.toNanos(WINDOW_MS))) {
            reset(false);
        }
        return false;
    }
}
