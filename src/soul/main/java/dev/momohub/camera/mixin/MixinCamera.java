package dev.momohub.camera.mixin;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.config.Configs;
import net.minecraft.client.Camera;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
public abstract class MixinCamera {

    @Inject(method = {"getFluidInCamera", "getFogType"}, at = @At("HEAD"), cancellable = true)
    private void momohub_camera$disableFluidFog(CallbackInfoReturnable<FogType> cir) {
        if (CameraState.isActive() && Configs.options.clearVision) {
            cir.setReturnValue(FogType.NONE);
        }
    }
}
