package dev.momohub.camera.mixin;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.camera.SoulCameraEntity;
import dev.momohub.camera.enums.CrosshairSource;
import dev.momohub.camera.interaction.InteractionGuard;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class MixinEntity {

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$routeTurnToSoul(double yawChange, double pitchChange, CallbackInfo ci) {
        Object self = this;
        if (!(self instanceof LocalPlayer) || self instanceof SoulCameraEntity || !CameraState.isActive()) {
            return;
        }
        if (InteractionGuard.source() == CrosshairSource.BODY) {
            return;
        }
        CameraState.getSoulCamera().updateCameraRotations((float) yawChange, (float) pitchChange);
        ci.cancel();
    }

    @Inject(method = "turn", at = @At("TAIL"))
    private void momohub_camera$syncBodyTurn(double yawChange, double pitchChange, CallbackInfo ci) {
        Object self = this;
        if (self instanceof LocalPlayer p && !(self instanceof SoulCameraEntity) && CameraState.isActive()
                && InteractionGuard.source() == CrosshairSource.BODY) {
            CameraState.getSoulCamera().setCameraRotations(p.getYRot(), p.getXRot());
        }
    }
}
