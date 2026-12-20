package dev.momohub.camera.interaction;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.Entity;

/**
 * Temporarily syncs the body's rotation to the soul camera during an interaction
 * and restores the original server facing after placement settles.
 */
public final class SoulFacing {
    private record Saved(
            float yaw, float pitch,
            float yRotO, float xRotO,
            float headYaw, float bodyYaw,
            float xBob, float yBob,
            float xBobO, float yBobO
    ) {
    }

    private static Saved saved;
    private static boolean applied;
    private static int depth;
    private static boolean restorePending;
    private static int restoreDelayTicks;

    private SoulFacing() {
    }

    public static boolean isApplied() {
        return applied;
    }

    public static void beginFromCamera(Minecraft client) {
        if (!SoulInteractionHandler.isActive(client) || client.player.connection == null) {
            return;
        }
        if (applied) {
            depth++;
            return;
        }
        Entity camera = CameraState.getCamera();
        if (camera == null || camera == client.player) {
            return;
        }
        begin(client, camera.getYRot(), camera.getXRot());
    }

    public static void begin(Minecraft client, float yaw, float pitch) {
        LocalPlayer player = client.player;
        saved = new Saved(
                player.getYRot(),
                player.getXRot(),
                player.yRotO,
                player.xRotO,
                player.getYHeadRot(),
                player.yBodyRot,
                player.xBob,
                player.yBob,
                player.xBobO,
                player.yBobO
        );
        restorePending = false;

        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
        player.setYHeadRot(yaw);
        player.setYBodyRot(yaw);
        player.xBob = pitch;
        player.yBob = yaw;
        player.xBobO = pitch;
        player.yBobO = yaw;
        player.connection.send(new ServerboundMovePlayerPacket.Rot(
                yaw, pitch, player.onGround(), player.horizontalCollision
        ));
        applied = true;
        depth = 1;
    }

    public static void end(Minecraft client) {
        if (!applied) {
            return;
        }
        if (depth > 1) {
            depth--;
            return;
        }
        applied = false;
        depth = 0;
        if (client == null || client.player == null || client.player.connection == null || saved == null) {
            return;
        }
        LocalPlayer player = client.player;
        player.setYRot(saved.yaw());
        player.setXRot(saved.pitch());
        player.yRotO = saved.yRotO();
        player.xRotO = saved.xRotO();
        player.setYHeadRot(saved.headYaw());
        player.setYBodyRot(saved.bodyYaw());
        player.xBob = player.xBobO = saved.pitch();
        player.yBob = player.yBobO = saved.yaw();

        restorePending = Configs.options.waitServerHead;
        if (restorePending) {
            restoreDelayTicks = 1;
        } else {
            player.connection.send(new ServerboundMovePlayerPacket.Rot(
                    saved.yaw(), saved.pitch(), player.onGround(), player.horizontalCollision
            ));
        }
    }

    public static void tick(Minecraft client) {
        if (!restorePending || restoreDelayTicks-- > 0) {
            return;
        }
        restorePending = false;
        if (client != null && client.player != null && client.player.connection != null && saved != null) {
            client.player.connection.send(new ServerboundMovePlayerPacket.Rot(
                    saved.yaw(),
                    saved.pitch(),
                    client.player.onGround(),
                    client.player.horizontalCollision
            ));
        }
    }

    public static void reset() {
        saved = null;
        applied = false;
        depth = 0;
        restorePending = false;
        restoreDelayTicks = 0;
    }
}
