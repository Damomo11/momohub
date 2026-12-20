package dev.momohub.ghast;

/** Per-extraction snapshot. No live player or entity is retained on the render thread. */
public interface GhastVisibility {
    boolean momohub$hidden();
    void momohub$setHidden(boolean hidden);

    static boolean shouldHide(boolean enabled, boolean firstPerson, boolean mountedVehicle, float pitch) {
        return enabled && firstPerson && mountedVehicle && pitch >= 20.0f;
    }
}
