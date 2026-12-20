package dev.momohub.camera.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.config.Configs;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides first-person hands in MC 26.3 when {@code showHandInSoul} is disabled.
 */
@Mixin(GameRenderer.class)
public abstract class MixinGameRendererHand263 {

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$removeHandRender(CameraRenderState cameraRenderState,
                                              PlayerRenderState playerRenderState,
                                              GpuTextureView gpuTextureView,
                                              CallbackInfo ci) {
        if (CameraState.isActive() && !Configs.options.showHand) {
            ci.cancel();
        }
    }
}
