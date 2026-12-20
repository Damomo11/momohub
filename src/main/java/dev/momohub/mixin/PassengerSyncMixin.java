package dev.momohub.mixin;

import dev.momohub.ghast.runtime.DismountPrediction;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class PassengerSyncMixin {
    // At TAIL vanilla has applied the real seat order (including a rejected dismount).
    @Inject(method = "handleSetEntityPassengersPacket", at = @At("TAIL"))
    private void momohub$seats(ClientboundSetPassengersPacket packet, CallbackInfo ci) {
        DismountPrediction.passengers((ClientPacketListener)(Object)this, packet.getVehicle());
    }

    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void momohub$position(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        DismountPrediction.position((ClientPacketListener)(Object)this);
    }
}
