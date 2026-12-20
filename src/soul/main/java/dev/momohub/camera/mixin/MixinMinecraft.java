package dev.momohub.camera.mixin;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.camera.SoulCameraEntity;
import dev.momohub.camera.config.Configs;
import dev.momohub.camera.enums.CrosshairSource;
import dev.momohub.camera.interaction.InteractionGuard;
import dev.momohub.camera.interaction.SoulInteractionHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Inject(method = "pick", at = @At("TAIL"))
    private void momohub_camera$useSoulCrosshair(float partialTicks, CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        if (client.player == null || !CameraState.isActive()) {
            return;
        }
        if (InteractionGuard.source() == CrosshairSource.OFF) {
            return;
        }
        LocalPlayer tracePlayer = InteractionGuard.source() == CrosshairSource.BODY
                ? client.player
                : CameraState.getCamera();
        HitResult target = tracePlayer.raycastHitResult(partialTicks, tracePlayer);
        if (target instanceof EntityHitResult entityHitResult
                && (!Configs.options.entityInteract || entityHitResult.getEntity() == client.player)) {
            Vec3 loc = target.getLocation();
            Vec3 view = tracePlayer.getViewVector(1.0F);
            target = BlockHitResult.miss(loc, Direction.getApproximateNearest(view.x, view.y, view.z), BlockPos.containing(loc));
        }
        client.hitResult = target;
        client.crosshairPickEntity = target instanceof EntityHitResult entityHitResult ? entityHitResult.getEntity() : null;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void momohub_camera$snapAim(CallbackInfo ci) {
        SoulInteractionHandler.tick(Minecraft.getInstance());
        if (!CameraState.isActive()) {
            return;
        }

        if (Configs.snapHeld) {
            SoulCameraEntity camera = CameraState.getSoulCamera();
            LocalPlayer camPlayer = camera.asPlayer();
            float snappedYaw = Mth.wrapDegrees(Math.round(camPlayer.getYRot() / 90F) * 90F);
            camera.setCameraRotations(snappedYaw, momohub_camera$snapPitch(camPlayer.getXRot()));
        }
    }

    @Unique
    private static float momohub_camera$snapPitch(float pitch) {
        if (pitch >= 45F) {
            return 90F;
        }
        if (pitch <= -45F) {
            return -90F;
        }
        return 0F;
    }
}
