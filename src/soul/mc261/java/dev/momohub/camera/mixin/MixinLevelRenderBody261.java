package dev.momohub.camera.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.momohub.camera.render.HudRenderGuard;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps rendering the player's body in MC 26.1 when {@code showBodyInSoul} is enabled.
 */
@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderBody261 {

    @WrapOperation(
            method = "extractVisibleEntities",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/Camera;entity()Lnet/minecraft/world/entity/Entity;",
                    ordinal = 3)
    )
    private static Entity momohub_camera$showBodyInSoul(Camera camera, Operation<Entity> original) {
        if (HudRenderGuard.shouldShowBodyInstead()) {
            return Minecraft.getInstance().player;
        }
        return original.call(camera);
    }
}
