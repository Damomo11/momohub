package dev.momohub.camera.camera;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Common marker and control contract implemented by version-specific camera entities
 * ({@link CameraEntity} on MC 26.1-26.2 and {@code CameraEntity263} on MC 26.3).
 */
public interface SoulCameraEntity {
    default LocalPlayer asPlayer() {
        return (LocalPlayer) this;
    }

    default void setCameraRotations(float yaw, float pitch) {
        CameraEntityLogic.setCameraRotations(asPlayer(), yaw, pitch);
    }

    default void updateCameraRotations(float yawChange, float pitchChange) {
        CameraEntityLogic.updateCameraRotations(asPlayer(), yawChange, pitchChange);
    }

    default Vec3 toWorldMotion(double forward, double up, double strafe, double scale) {
        return CameraEntityLogic.toWorldMotion(asPlayer(), forward, up, strafe, scale);
    }

    default void moveBy(Vec3 motion) {
        CameraEntityLogic.moveBy(asPlayer(), motion);
    }

    default void updateLastTickPosition() {
        CameraEntityLogic.updateLastTickPosition(asPlayer());
    }

    default void snapTo(double x, double y, double z, float yaw, float pitch) {
        CameraEntityLogic.snapTo(asPlayer(), x, y, z, yaw, pitch);
    }
}
