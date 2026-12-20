package dev.momohub.camera.mixin;

import dev.momohub.camera.camera.CameraState;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Remove only rotational hand lag; keep attack, equip, map and use-item animations. */
@Mixin(ItemInHandRenderer.class)
public abstract class MixinHandStability {
    @ModifyArg(method = {"renderHandsWithItems", "submitHandsWithItems"},
            at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;"),
            index = 0, require = 2)
    private float momohub_camera$stableHands(float degrees) {
        return CameraState.isActive() ? 0F : degrees;
    }
}
