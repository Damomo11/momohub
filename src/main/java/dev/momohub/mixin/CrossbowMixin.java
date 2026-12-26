package dev.momohub.mixin;

import dev.momohub.crossbow.runtime.AxShulkersArrowRefill;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class CrossbowMixin {
    @Shadow private void startUseItem() {}
    @Inject(method="startUseItem",at=@At("HEAD"))
    private void momohub$manualUse(CallbackInfo ci) {
        dev.momohub.trade.runtime.TradeClient.manualUse();
    }

    @Inject(method="tick",at=@At("RETURN"))
    private void momohub$use(CallbackInfo ci) {
        if(AxShulkersArrowRefill.shouldFire((Minecraft)(Object)this)) startUseItem();
    }
}
