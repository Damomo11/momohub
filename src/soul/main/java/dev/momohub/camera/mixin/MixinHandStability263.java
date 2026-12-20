package dev.momohub.camera.mixin;

import dev.momohub.camera.camera.CameraState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 26.3 submits extracted hand state through a separate renderer. */
@Pseudo
@Mixin(targets = "net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer")
public abstract class MixinHandStability263 {
    @ModifyArg(method = "submitHandsWithItems",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V"),
            index = 1, require = 2)
    private float momohub_camera$stableHands(float degrees) {
        return CameraState.isActive() ? 0F : degrees;
    }
}
