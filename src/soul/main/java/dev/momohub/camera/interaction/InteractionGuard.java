package dev.momohub.camera.interaction;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.config.Configs;
import dev.momohub.camera.enums.CrosshairSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class InteractionGuard {
    private static final Minecraft MC = Minecraft.getInstance();

    private InteractionGuard() {
    }

    public static CrosshairSource source() {
        return (CrosshairSource) CrosshairSource.values()[Configs.options.crosshair];
    }

    public static boolean shouldBlockClicks() {
        return CameraState.isSoulOut() && source() == CrosshairSource.OFF;
    }

    public static double placeRange() {
        double configured = (Configs.options.place / 2.0);
        return configured > 0 ? configured : MC.player != null ? MC.player.blockInteractionRange() : 4.5;
    }

    public static double breakRange() {
        double configured = (Configs.options.destroy / 2.0);
        return configured > 0 ? configured : MC.player != null ? MC.player.blockInteractionRange() : 4.5;
    }

    public static double entityRange() {
        double configured = (Configs.options.entity / 2.0);
        return configured > 0 ? configured : MC.player != null ? MC.player.entityInteractionRange() : 3.0;
    }

    public static double cameraBlockRange() {
        if (!CameraState.isActive() || !inSoulMode()) {
            return -1;
        }
        return Math.max(placeRange(), breakRange());
    }

    public static double cameraEntityRange() {
        if (!CameraState.isActive() || !inSoulMode()) {
            return -1;
        }
        return entityRange();
    }

    public static boolean isOutsideSoulBlockRange(BlockPos pos, boolean isBreak) {
        if (!CameraState.isActive() || !inSoulMode() || MC.player == null) {
            return false;
        }
        if (Configs.options.respectServerCap && !MC.player.isWithinBlockInteractionRange(pos, 1.0)) {
            return true;
        }
        double limit = isBreak ? breakRange() : placeRange();
        return CameraState.getCamera().getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > limit + 1.0;
    }

    public static boolean isOutsideSoulEntityRange(Entity target) {
        if (!CameraState.isActive() || !inSoulMode() || MC.player == null) {
            return false;
        }
        if (Configs.options.respectServerCap
                && !MC.player.isWithinEntityInteractionRange(target.getBoundingBox(), 1.0)) {
            return true;
        }
        double limit = entityRange();
        return CameraState.getCamera().getEyePosition().distanceTo(target.position()) > limit + 1.0;
    }

    private static boolean inSoulMode() {
        return source() == CrosshairSource.SOUL;
    }
}
