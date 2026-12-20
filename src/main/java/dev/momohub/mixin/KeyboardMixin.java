package dev.momohub.mixin;

import dev.momohub.Keys;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardMixin {
    @Inject(method="keyPress",at=@At("HEAD"))
    private void momohub$input(long window,int action,KeyEvent event,CallbackInfo ci) {
        Keys.event(window,action,event);
    }
}
