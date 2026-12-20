package dev.momohub.mixin;

import dev.momohub.ghast.runtime.FlightClient;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
abstract class JumpMixin {
    @Inject(method = "setDown", at = @At("HEAD"))
    private void momohub$key(boolean down, CallbackInfo ci) {
        FlightClient.keyChanged((KeyMapping)(Object)this, down, System.nanoTime());
    }
}
