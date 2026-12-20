package dev.momohub.camera.interaction;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.config.Configs;
import net.minecraft.client.player.LocalPlayer;

/**
 * Enforces vanilla's 1-place and 1-break per tick rate limit while soul out.
 */
public final class ClickRateLimiter {
    private static int lastPlaceTick = -1;
    private static int lastBreakTick = -1;

    private ClickRateLimiter() {
    }

    public static boolean allowPlace(LocalPlayer player) {
        if (!CameraState.isActive() || !Configs.options.vanillaRateLimit || player == null) {
            return true;
        }
        return lastPlaceTick != player.tickCount;
    }

    public static void markPlaced(LocalPlayer player) {
        if (player != null) {
            lastPlaceTick = player.tickCount;
        }
    }

    public static boolean allowBreak(LocalPlayer player) {
        if (!CameraState.isActive() || !Configs.options.vanillaRateLimit || player == null) {
            return true;
        }
        if (lastBreakTick == player.tickCount) {
            return false;
        }
        lastBreakTick = player.tickCount;
        return true;
    }

    public static void reset() {
        lastPlaceTick = -1;
        lastBreakTick = -1;
    }
}
