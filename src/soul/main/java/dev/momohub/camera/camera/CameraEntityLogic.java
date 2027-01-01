package dev.momohub.camera.camera;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shared initialization, movement, and rotation logic for {@link SoulCameraEntity} implementations.
 */
public final class CameraEntityLogic {
    private static final int INITIAL_CAMERA_ID = -1_000_000;
    private static final AtomicInteger CAMERA_ENTITY_ID = new AtomicInteger(INITIAL_CAMERA_ID);

    private CameraEntityLogic() {
    }

    /**
     * Configures client-only physics and assigns a unique non-zero negative entity ID
     * so renderers/mods (e.g. Iris) inspecting camera entity IDs never throw.
     */
    public static void initializeCamera(LocalPlayer camera, ClientLevel level) {
        camera.noPhysics = true;
        int id = CAMERA_ENTITY_ID.getAndDecrement();
        for (int i = 0; i < 1024 && (id == 0 || (level != null && level.getEntity(id) != null)); i++) {
            id = CAMERA_ENTITY_ID.getAndDecrement();
            if (id >= 0) {
                CAMERA_ENTITY_ID.set(INITIAL_CAMERA_ID);
                id = CAMERA_ENTITY_ID.getAndDecrement();
            }
        }
        if (id == 0) {
            id = INITIAL_CAMERA_ID;
        }
        camera.setId(id);
    }

    public static void setCameraRotations(LocalPlayer camera, float yaw, float pitch) {
        camera.setYRot(yaw);
        camera.setXRot(pitch);
        camera.yRotO = yaw;
        camera.xRotO = pitch;
        camera.setYHeadRot(yaw);
        camera.yHeadRotO = yaw;
        camera.yBodyRot = yaw;
        camera.yBodyRotO = yaw;
    }

    public static void updateCameraRotations(LocalPlayer camera, float yawChange, float pitchChange) {
        float yaw = camera.getYRot() + yawChange * 0.15F;
        float pitch = Math.clamp(camera.getXRot() + pitchChange * 0.15F, -90F, 90F);
        setCameraRotations(camera, yaw, pitch);
    }

    public static Vec3 toWorldMotion(LocalPlayer camera, double forward, double up, double strafe, double scale) {
        float yaw = camera.getYRot();
        double xFactor = Math.sin(yaw * Math.PI / 180.0);
        double zFactor = Math.cos(yaw * Math.PI / 180.0);

        double x = (strafe * zFactor - forward * xFactor) * scale;
        double y = up * scale;
        double z = (forward * zFactor + strafe * xFactor) * scale;
        return new Vec3(x, y, z);
    }

    public static void moveBy(LocalPlayer camera, Vec3 motion) {
        camera.setDeltaMovement(motion);
        camera.setPos(camera.getX() + motion.x, camera.getY() + motion.y, camera.getZ() + motion.z);
    }

    public static void updateLastTickPosition(LocalPlayer camera) {
        camera.xo = camera.getX();
        camera.yo = camera.getY();
        camera.zo = camera.getZ();

        camera.xOld = camera.getX();
        camera.yOld = camera.getY();
        camera.zOld = camera.getZ();
        camera.xRotO = camera.getXRot();
        camera.yRotO = camera.getYRot();
        camera.yHeadRotO = camera.yHeadRot;
        camera.yBodyRotO = camera.yBodyRot;
        camera.moveDist = 0F;
        camera.avatarState().tick(camera.position(), Vec3.ZERO);
        camera.avatarState().resetBob();
    }

    public static void snapTo(LocalPlayer camera, double x, double y, double z, float yaw, float pitch) {
        camera.absSnapTo(x, y, z);
        setCameraRotations(camera, yaw, pitch);
    }
}
