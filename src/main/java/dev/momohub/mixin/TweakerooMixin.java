package dev.momohub.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.momohub.shulker.ShulkerCompat;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets="fi.dy.masa.tweakeroo.util.InventoryUtils",remap=false)
public abstract class TweakerooMixin {
    @WrapOperation(method={"preRestockHand","findSlotWithItem"},require=0,remap=false,
        at=@At(value="INVOKE",remap=false,
            target="Lfi/dy/masa/malilib/util/InventoryUtils;areStacksEqualIgnoreDurability(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean momohub$restock(ItemStack a,ItemStack b,Operation<Boolean> original) {
        return original.call(a,b) || ShulkerCompat.match(a,b);
    }
}
