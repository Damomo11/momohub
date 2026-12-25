package dev.momohub.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.momohub.assist.runtime.AssistClient;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TridentItem.class)
abstract class TridentMixin {
    @WrapOperation(method={"use","releaseUsing"},at=@At(value="INVOKE",
        target="Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
    private boolean momohub$canUseRiptide(Player player,Operation<Boolean> original) {
        return AssistClient.tridentEnabled(player) || original.call(player);
    }
}
