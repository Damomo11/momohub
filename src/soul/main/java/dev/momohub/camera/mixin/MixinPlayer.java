package dev.momohub.camera.mixin;

import dev.momohub.camera.camera.SoulCameraEntity;
import dev.momohub.camera.interaction.SoulSneak;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class MixinPlayer {

    @Inject(method = "isSecondaryUseActive", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$cancelInteractionFromSoul(CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (self instanceof LocalPlayer && !(self instanceof SoulCameraEntity)
                && SoulSneak.shouldForceSecondaryUse(Minecraft.getInstance())) {
            cir.setReturnValue(true);
        }
    }
}
