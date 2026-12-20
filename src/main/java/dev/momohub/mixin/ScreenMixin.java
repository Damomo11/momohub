package dev.momohub.mixin;

import dev.momohub.ghast.runtime.FlightClient;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenMixin {
    @Inject(method = "init(II)V", at = @At("HEAD"))
    private void momohub$pause(int width, int height, CallbackInfo ci) {
        FlightClient.suspend();
    }
}
