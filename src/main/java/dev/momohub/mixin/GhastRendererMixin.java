package dev.momohub.mixin;

import dev.momohub.ghast.GhastVisibility;
import dev.momohub.ghast.runtime.FlightClient;
import net.minecraft.client.renderer.entity.HappyGhastRenderer;
import net.minecraft.client.renderer.entity.state.HappyGhastRenderState;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HappyGhastRenderer.class)
abstract class GhastRendererMixin {
    // Use the typed implementation, never the compiler's bridge methods. Always
    // overwrite the bit, even when a renderer reuses a state for another ghast.
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/animal/happyghast/HappyGhast;"
        + "Lnet/minecraft/client/renderer/entity/state/HappyGhastRenderState;F)V", at = @At("TAIL"))
    private void momohub$capture(HappyGhast ghast, HappyGhastRenderState state, float partial, CallbackInfo ci) {
        ((GhastVisibility) state).momohub$setHidden(FlightClient.hideModel(ghast));
    }
}
