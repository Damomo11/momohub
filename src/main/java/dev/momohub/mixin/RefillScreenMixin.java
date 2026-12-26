package dev.momohub.mixin;

import dev.momohub.crossbow.runtime.AxShulkersArrowRefill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class) // screen owner
abstract class RefillScreenMixin {
	@Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
	private void crossbowPlus$hideAxShulkersScreen(Screen newScreen, CallbackInfo callbackInfo) {
        dev.momohub.trade.runtime.TradeClient.opening(newScreen);
        dev.momohub.account.runtime.Accounts.opening(newScreen);
		if (dev.momohub.store.runtime.StoreClient.hide(newScreen)
            || dev.momohub.vault.runtime.VaultRefill.hide(Minecraft.getInstance(),newScreen)
            || AxShulkersArrowRefill.shouldSuppressScreen(Minecraft.getInstance(), newScreen)) {
			callbackInfo.cancel();
		}
	}
}
