package dev.momohub.camera.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.momohub.camera.camera.CameraState;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer {

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$disableSoulViewBob(CameraRenderState cameraRenderState, PoseStack poseStack, CallbackInfo ci) {
        if (CameraState.isActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$disableSoulHurtBob(CameraRenderState cameraRenderState, PoseStack poseStack, CallbackInfo ci) {
        if (CameraState.isActive()) {
            ci.cancel();
        }
    }
}
