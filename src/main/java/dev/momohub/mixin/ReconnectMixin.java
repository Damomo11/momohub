package dev.momohub.mixin;

import dev.momohub.account.runtime.Accounts;
import dev.momohub.account.runtime.Reconnect;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisconnectedScreen.class)
abstract class ReconnectMixin extends Screen {
    @Shadow @Final private Screen parent;
    @Shadow @Final private DisconnectionDetails details;
    @Shadow @Final private LinearLayout layout;
    @Unique private Reconnect momohub$retry;

    protected ReconnectMixin(Component title) { super(title); }

    @Inject(method="init", at=@At(value="INVOKE",
        target="Lnet/minecraft/client/gui/layouts/LinearLayout;arrangeElements()V"))
    private void momohub$init(CallbackInfo ci) {
        if (momohub$retry != null) return;
        momohub$retry = Accounts.disconnected(this, parent, details.reason());
        if (momohub$retry != null) layout.addChild(momohub$retry.button());
    }

    @Override public void tick() {
        super.tick();
        if (momohub$retry != null) momohub$retry.tick();
    }

    @Override public void removed() {
        if (momohub$retry != null) momohub$retry.cancel();
        super.removed();
    }
}
