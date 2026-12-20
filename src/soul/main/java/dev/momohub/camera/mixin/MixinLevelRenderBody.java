package dev.momohub.camera.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.momohub.camera.render.HudRenderGuard;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelExtractor.class)
public abstract class MixinLevelRenderBody {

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
