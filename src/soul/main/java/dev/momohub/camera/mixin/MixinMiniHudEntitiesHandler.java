package dev.momohub.camera.mixin;

import dev.momohub.camera.network.ServuxBlockEntityClient;
import fi.dy.masa.malilib.network.IClientPayloadData;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes incoming MiniHUD Servux entity_data packets when MiniHUD owns the channel.
 */
@Pseudo
@Mixin(targets = "fi.dy.masa.minihud.network.ServuxEntitiesHandler", remap = false)
public abstract class MixinMiniHudEntitiesHandler {

    @Inject(method = "decodeClientData", at = @At("HEAD"), require = 0)
    private void momohub_camera$observeEntityData(Identifier channel, IClientPayloadData packet, CallbackInfo ci) {
        ServuxBlockEntityClient.observeMiniHudPacket(channel, packet);
    }
}
