package dev.momohub.mixin;

import dev.momohub.shulker.ShulkerCompat;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="fi.dy.masa.itemscroller.util.InventoryUtils",remap=false)
public abstract class ItemScrollerMixin {
    @Inject(method="areStacksEqual",at=@At("HEAD"),cancellable=true)
    private static void momohub$compare(ItemStack a,ItemStack b,CallbackInfoReturnable<Boolean> result) {
        if(ShulkerCompat.match(a,b)) result.setReturnValue(true);
    }
}
