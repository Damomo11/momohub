package dev.momohub.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.momohub.assist.runtime.AssistClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class BeaconMouseMixin {
    @Inject(method="onButton",at=@At("HEAD"),cancellable=true)
    private void momohub$deployBeacon(long window,MouseButtonInfo event,int action,CallbackInfo ci) {
        if(action!=InputConstants.PRESS || event.button()!=InputConstants.MOUSE_BUTTON_MIDDLE) return;
        var client=Minecraft.getInstance();
        if(client.getWindow().handle()==window && AssistClient.startDeployment(client)) ci.cancel();
    }
}
