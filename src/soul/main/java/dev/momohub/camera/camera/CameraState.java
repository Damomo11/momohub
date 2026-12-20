package dev.momohub.camera.camera;

import dev.momohub.camera.SoulOutPlus;
import dev.momohub.camera.compat.McCompat;
import dev.momohub.camera.config.Configs;
import dev.momohub.camera.interaction.SoulInteractionHandler;
import dev.momohub.camera.movement.BodyWalkController;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.chat.ChatAbilities;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

public final class CameraState {
    private static final Minecraft MC = Minecraft.getInstance();

    private static SoulCameraEntity camera;
    private static Entity originalCameraEntity;
    private static boolean originalCameraWasPlayer;
    private static boolean cullChunksOriginal;
    private static Vec3 rememberedPos;
    private static float rememberedYaw;
    private static float rememberedPitch;
    private static Vec3 velocity = Vec3.ZERO;
    private static float lastPlayerHealth = -1F;

    private static boolean soulOut;

    private CameraState() {
    }

    public static boolean isSoulOut() {
        return soulOut;
    }

    public static boolean isActive() {
        return soulOut && camera != null;
    }

    public static boolean originalCameraWasPlayer() {
        return originalCameraWasPlayer;
    }

    public static LocalPlayer getCamera() {
        return camera != null ? camera.asPlayer() : null;
    }

    public static SoulCameraEntity getSoulCamera() {
        return camera;
    }

    public static void toggle() {
        if (isSoulOut()) {
            removeCamera();
        } else {
            createCamera();
        }
    }

    private static SoulCameraEntity instantiateCamera(
            Minecraft mc,
            ClientLevel level,
            ClientPacketListener connection,
            StatsCounter stats,
            ClientRecipeBook recipeBook,
            Input input,
            ChatAbilities chatAbilities
    ) {
        if (McCompat.isMc263()) {
            try {
                Class<?> cls = Class.forName("dev.momohub.camera.camera.CameraEntity263");
                return (SoulCameraEntity) cls.getConstructor(
                        Minecraft.class, ClientLevel.class, ClientPacketListener.class,
                        StatsCounter.class, ClientRecipeBook.class, Input.class, ChatAbilities.class
                ).newInstance(mc, level, connection, stats, recipeBook, input, chatAbilities);
            } catch (Throwable t) {
                throw new IllegalStateException("Failed to create MC 26.3 camera entity", t);
            }
        }
        return new CameraEntity(mc, level, connection, stats, recipeBook, input, chatAbilities);
    }

    private static void createCamera() {
        LocalPlayer player = MC.player;
        if (player == null || MC.level == null) {
            SoulOutPlus.LOGGER.warn("createCamera skipped: player/level null");
            return;
        }

        if (MC.getCameraEntity() != player) {
            SoulOutPlus.LOGGER.warn("createCamera blocked: camera entity = {}", MC.getCameraEntity());
            if (Configs.options.conflictGuard) {
                player.sendSystemMessage(Component.translatable("momohub_camera.message.conflict_guard"));
            }
            return;
        }

        StatsCounter stats = player.getStats();
        ClientRecipeBook recipeBook = player.getRecipeBook();
        ClientLevel level = MC.level;

        camera = instantiateCamera(MC, level, MC.getConnection(), stats, recipeBook,
                Input.EMPTY, player.chatAbilities());
        originalCameraEntity = MC.getCameraEntity();
        originalCameraWasPlayer = originalCameraEntity == player;
        cullChunksOriginal = MC.smartCull;

        float yaw = player.getYRot();
        float pitch = player.getXRot();
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        if (Configs.options.rememberCameraPos && rememberedPos != null) {
            x = rememberedPos.x;
            y = rememberedPos.y;
            z = rememberedPos.z;
            yaw = rememberedYaw;
            pitch = rememberedPitch;
        }
        camera.snapTo(x, y, z, yaw, pitch);
        player.xBob = player.xBobO = player.getXRot();
        player.yBob = player.yBobO = player.getYRot();
        velocity = Vec3.ZERO;
        lastPlayerHealth = player.getHealth();

        MC.setCameraEntity(camera.asPlayer());
        MC.smartCull = false;
        soulOut = true;

        SoulOutPlus.LOGGER.debug("soul out: camera created at [{}, {}, {}] yaw={} pitch={}",
                x, y, z, yaw, pitch);
        player.sendOverlayMessage(Component.translatable("momohub_camera.message.soul_out"));
    }

    private static void removeCamera() {
        BodyWalkController.cancel();
        if (MC.level != null && camera != null) {
            MC.setCameraEntity(originalCameraWasPlayer ? MC.player : originalCameraEntity);
            MC.smartCull = cullChunksOriginal;
            LocalPlayer camPlayer = camera.asPlayer();
            rememberedPos = new Vec3(camPlayer.getX(), camPlayer.getY(), camPlayer.getZ());
            rememberedYaw = camPlayer.getYRot();
            rememberedPitch = camPlayer.getXRot();
        }
        originalCameraEntity = null;
        originalCameraWasPlayer = false;
        camera = null;
        velocity = Vec3.ZERO;
        lastPlayerHealth = -1F;
        soulOut = false;
        SoulInteractionHandler.reset();
        if (MC.player != null) {
            MC.player.sendOverlayMessage(Component.translatable("momohub_camera.message.soul_in"));
        }
    }

    public static void forceRemove() {
        if (isSoulOut()) {
            removeCamera();
        }
        rememberedPos = null;
    }

    public static void safetyTick() {
        if (!isActive() || MC.player == null || !Configs.options.autoReturnOnDamage) {
            return;
        }
        LocalPlayer player = MC.player;
        float health = player.getHealth();
        if (lastPlayerHealth < 0F) {
            lastPlayerHealth = health;
            return;
        }
        boolean damaged = health < lastPlayerHealth || player.hurtTime == 10;
        lastPlayerHealth = health;
        double minHealth = (Configs.options.health / 2.0);
        if (damaged && health <= minHealth) {
            removeCamera();
            player.sendOverlayMessage(Component.translatable(
                    "momohub_camera.message.auto_return_damage",
                    String.format(Locale.ROOT, "%.1f", health)
            ));
        }
    }

    public static void movementTick() {
        if (!isActive() || MC.player == null) {
            return;
        }

        var options = MC.options;
        double speed = (Configs.options.speed / 100.0) * 0.7;

        double forward = 0;
        double strafe = 0;
        double up = 0;
        if (options.keyUp.isDown()) forward += 1;
        if (options.keyDown.isDown()) forward -= 1;
        if (options.keyLeft.isDown()) strafe += 1;
        if (options.keyRight.isDown()) strafe -= 1;
        if (options.keyJump.isDown()) up += 1;
        if (options.keyShift.isDown()) up -= 1;
        boolean sprinting = options.keySprint.isDown();

        camera.updateLastTickPosition();
        double scaled = sprinting ? speed * 3 : speed;
        Vec3 wish = camera.toWorldMotion(forward, up, strafe, scaled);
        velocity = Configs.options.cameraInertia
                ? velocity.scale(0.6).add(wish.scale(0.4))
                : wish;
        camera.moveBy(velocity);
    }

    public static void teleportToBody() {
        if (camera == null || MC.player == null) {
            return;
        }
        float yaw = MC.player.getYRot();
        float pitch = MC.player.getXRot();
        camera.snapTo(MC.player.getX(), MC.player.getY(), MC.player.getZ(), yaw, pitch);
        velocity = Vec3.ZERO;
    }
}
