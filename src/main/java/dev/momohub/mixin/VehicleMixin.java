package dev.momohub.mixin;

import dev.momohub.ghast.runtime.FlightServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class VehicleMixin {
    @Shadow public ServerPlayer player;

    @ModifyConstant(method = "handleMoveVehicle", constant = @Constant(doubleValue = 100.0), require = 1, allow = 1)
    private double momohub$speedLimit(double original) {
        return FlightServer.threshold(player, original);
    }
}
