package dev.momohub.mixin;

import dev.momohub.shulker.ItemTypeAccess;
import dev.momohub.shulker.ShulkerCompat;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="org.anti_ad.mc.ipnext.item.ItemType",remap=false)
public abstract class ItemTypeMixin implements ItemTypeAccess {
    @Shadow(remap=false) public abstract Item getItem();
    @Shadow(remap=false) public abstract PatchedDataComponentMap getTag();

    @Override public Item momohub$item() { return getItem(); }
    @Override public DataComponentMap momohub$components() { return getTag(); }

    @Inject(method="equals",at=@At("HEAD"),cancellable=true)
    private void momohub$equals(Object other,CallbackInfoReturnable<Boolean> result) {
        if(other instanceof ItemTypeAccess that && ShulkerCompat.active(getItem())) {
            result.setReturnValue(getItem()==that.momohub$item()
                && ShulkerCompat.sameComponents(getTag(),that.momohub$components()));
        }
    }

    @Inject(method="hashCode",at=@At("HEAD"),cancellable=true)
    private void momohub$hash(CallbackInfoReturnable<Integer> result) {
        if(ShulkerCompat.active(getItem()))
            result.setReturnValue(31*getItem().hashCode()+ShulkerCompat.componentsHash(getTag()));
    }
}
