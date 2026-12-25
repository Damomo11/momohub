package dev.momohub.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.momohub.players.runtime.PlayerDisplay;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemInHandRenderer.class)
abstract class PlayerHandsMixin {
    // Substitute only the render argument so vanilla still draws the empty arm.
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack momohub$visibleItem(ItemStack stack, @Local(argsOnly = true) InteractionHand hand) {
        var options = PlayerDisplay.activeOptions();
        return options != null && options.hideHand(hand == InteractionHand.MAIN_HAND) ? ItemStack.EMPTY : stack;
    }
}
