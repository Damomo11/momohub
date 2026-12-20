package dev.momohub.mixin;

import dev.momohub.ghast.runtime.FlightClient;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HappyGhast.class)
abstract class GhastMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void momohub$move(Vec3 input, CallbackInfo ci) {
        HappyGhast g = (HappyGhast)(Object)this;
        if (g.level().isClientSide() && FlightClient.travel(g)) ci.cancel();
    }
}
