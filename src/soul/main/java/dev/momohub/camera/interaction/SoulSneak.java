package dev.momohub.camera.interaction;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.config.Configs;
import dev.momohub.camera.enums.CrosshairSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.EntityHitResult;

import java.util.function.Supplier;

/**
 * Passes the physical Shift state through to block and entity interactions
 * while the player's body movement input is frozen in soul mode.
 */
public final class SoulSneak {
    private static boolean commandSent;
    private static boolean entityReleasePending;
    private static Input restoredInput;
    private static ClientPacketListener connection;

    private SoulSneak() {
    }

    public static boolean shouldSneakPlace(Minecraft client) {
        return SoulInteractionHandler.isActive(client)
                && Configs.options.shiftPassthrough
                && isSneakKeyPressed(client);
    }

    public static boolean shouldForceSecondaryUse(Minecraft client) {
        if (!CameraState.isActive()
                || InteractionGuard.source() == CrosshairSource.OFF
                || !Configs.options.shiftPassthrough
                || !isSneakKeyPressed(client)) {
            return false;
        }
        if (client.hitResult instanceof EntityHitResult) {
            return Configs.options.entityInteract;
        }
        return true;
    }

    public static void beginForUse(Minecraft client) {
        if (shouldSneakPlace(client)) {
            beginTemporarySneak(client);
        }
    }

    /**
     * In MC 26.x, entity interact packets carry the sneaking flag directly.
     * Temporarily send sneaking input if needed and restore after the interaction call.
     */
    public static boolean resolveEntitySneaking(Minecraft client, boolean originalSneaking) {
        if (originalSneaking
                || !CameraState.isActive()
                || InteractionGuard.source() == CrosshairSource.OFF
                || !Configs.options.shiftPassthrough
                || !Configs.options.entityInteract
                || !isSneakKeyPressed(client)) {
            return originalSneaking;
        }
        if (commandSent) {
            return true;
        }
        if (!beginTemporarySneak(client)) {
            return false;
        }
        entityReleasePending = true;
        return true;
    }

    public static InteractionResult wrapEntityUse(Minecraft client, Supplier<InteractionResult> use) {
        boolean borrowedSneak = commandSent;
        try {
            return use.get();
        } finally {
            if (!borrowedSneak) {
                endEntityUse(client);
            }
        }
    }

    public static void end(Minecraft client) {
        if (!commandSent) {
            return;
        }
        commandSent = false;
        Input restored = restoredInput;
        ClientPacketListener conn = connection;
        restoredInput = null;
        connection = null;
        if (client != null && client.getConnection() == conn && conn != null && restored != null) {
            conn.send(new ServerboundPlayerInputPacket(restored));
        }
    }

    public static void reset() {
        commandSent = false;
        entityReleasePending = false;
        restoredInput = null;
        connection = null;
    }

    private static void endEntityUse(Minecraft client) {
        if (!entityReleasePending) {
            return;
        }
        entityReleasePending = false;
        end(client);
    }

    private static boolean beginTemporarySneak(Minecraft client) {
        if (commandSent) {
            return true;
        }
        if (client == null || client.player == null || client.player.isPassenger()
                || client.player.input == null || client.player.input.keyPresses == null) {
            return false;
        }
        ClientPacketListener conn = client.getConnection();
        if (conn == null) {
            return false;
        }
        Input original = client.player.input.keyPresses;
        if (original.shift()) {
            return false;
        }
        restoredInput = original;
        connection = conn;
        Input sneaking = new Input(
                original.forward(),
                original.backward(),
                original.left(),
                original.right(),
                original.jump(),
                true,
                original.sprint()
        );
        conn.send(new ServerboundPlayerInputPacket(sneaking));
        commandSent = true;
        return true;
    }

    private static boolean isSneakKeyPressed(Minecraft client) {
        return client != null && client.options != null && client.options.keyShift.isDown();
    }
}
