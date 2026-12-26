package dev.momohub.mixin;

import dev.momohub.store.runtime.StoreClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class StorePacketMixin {
    @Inject(method="handleContainerContent",at=@At("RETURN"))
    private void momohub$barrel(ClientboundContainerSetContentPacket packet,CallbackInfo ci) {
        dev.momohub.crossbow.runtime.AxShulkersArrowRefill.received(packet.containerId(),packet.items().size());
        StoreClient.received(packet.containerId(),packet.items().size());
    }
}
