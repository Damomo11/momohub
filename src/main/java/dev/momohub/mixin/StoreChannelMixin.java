package dev.momohub.mixin;

import dev.momohub.store.runtime.StoreServux;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
abstract class StoreChannelMixin {
    @Inject(method="channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",at=@At("HEAD"))
    private void momohub$servux(ChannelHandlerContext context,Packet<?> packet,CallbackInfo ci) {
        if(packet instanceof ClientboundCustomPayloadPacket p) StoreServux.shared(p.payload());
    }
}
