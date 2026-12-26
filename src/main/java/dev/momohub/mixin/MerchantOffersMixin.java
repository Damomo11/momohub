package dev.momohub.mixin;

import dev.momohub.trade.runtime.TradeClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundMerchantOffersPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class MerchantOffersMixin {
    @Inject(method = "handleMerchantOffers", at = @At("RETURN"))
    private void momohub$offers(ClientboundMerchantOffersPacket packet, CallbackInfo ci) {
        TradeClient.onMerchantOffersUpdated(packet.getContainerId());
    }
}
