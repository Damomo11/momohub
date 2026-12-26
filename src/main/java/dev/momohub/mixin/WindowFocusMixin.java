package dev.momohub.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class) // focus pause owner
abstract class WindowFocusMixin {
    // Change only the focus-loss check, leaving manual pause and the saved setting intact.
    @ModifyExpressionValue(method = "pauseIfInactive", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/Options;pauseOnLostFocus:Z"))
    private boolean momohub$pauseOnLostFocus(boolean original) {
        return false;
    }
}
