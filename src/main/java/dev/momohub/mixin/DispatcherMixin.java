package dev.momohub.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.momohub.ghast.GhastVisibility;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HappyGhastRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
abstract class DispatcherMixin {
    // Cancel before the pose stack is pushed and before any equipment layer submits nodes.
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void momohub$submit(EntityRenderState state, CameraRenderState camera, double x, double y, double z,
                                PoseStack poses, SubmitNodeCollector nodes, CallbackInfo ci) {
        if (state instanceof HappyGhastRenderState && state instanceof GhastVisibility frame && frame.momohub$hidden()) {
            ci.cancel();
        }
    }
}
