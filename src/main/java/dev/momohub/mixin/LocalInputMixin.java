package dev.momohub.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.momohub.ghast.runtime.DismountPrediction;
import dev.momohub.ghast.runtime.FlightClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class LocalInputMixin implements DismountPrediction.SentInput {
    @Shadow private Input lastSentInput;

    @Override public void momohub$recordSent(Input input) {
        lastSentInput = input;
    }

    @Inject(method = "aiStep", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/ClientInput;tick()V", shift = At.Shift.AFTER))
    private void momohub$input(CallbackInfo ci) {
        FlightClient.filter((LocalPlayer)(Object)this);
    }

    // 26.1–26.2 compare inside tick; 26.3 moved the comparison into sendChanges.
    @ModifyExpressionValue(method = {"tick", "sendChanges"}, require = 1, allow = 1,
        at = @At(value = "FIELD", ordinal = 0,
            target = "Lnet/minecraft/client/player/LocalPlayer;lastSentInput:Lnet/minecraft/world/entity/player/Input;"))
    private Input momohub$packet(Input last) {
        LocalPlayer player = (LocalPlayer)(Object)this;
        FlightClient.filter(player);
        return DismountPrediction.deferComparison(player) ? player.input.keyPresses : last;
    }
}
