package dev.momohub.camera.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.config.Configs;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Disables suffocation and water screen overlays in MC 26.3 when clear vision is enabled.
 */
@Mixin(ScreenEffectRenderer.class)
public abstract class MixinScreenEffect263 {

    @Inject(method = "submitBlockSprite", at = @At("HEAD"), cancellable = true)
    private static void momohub_camera$disableWallOverlay(
            Identifier atlasLocation,
            float u0,
            float v0,
            float u1,
            float v1,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int color,
            CallbackInfo ci
    ) {
        if (CameraState.isActive() && Configs.options.clearVision) {
            ci.cancel();
        }
    }

    @Inject(method = "submitWater", at = @At("HEAD"), cancellable = true)
    private static void momohub_camera$disableWaterOverlay(
            PlayerRenderState.WaterOverlay waterOverlay,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CallbackInfo ci
    ) {
        if (CameraState.isActive() && Configs.options.clearVision) {
            ci.cancel();
        }
    }
}
