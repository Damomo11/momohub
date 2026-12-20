package dev.momohub.ghast;

/** A short reconciliation window, not a movement lock. Starts after the direct send. */
public final class DismountWindow {
    private int ticks = 5;
    private int comparisons = 2;

    // Don't immediately overwrite the direct shift packet with a key-up before
    // the server has ticked the rider. This never changes local crouching.
    public boolean deferComparison() {
        if (ticks == 0 || comparisons == 0) return false;
        --comparisons;
        return true;
    }

    public void confirm() { ticks = 0; }
    public boolean expiredThisTick() { return ticks > 0 && --ticks == 0; }
}
