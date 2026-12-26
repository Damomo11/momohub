package dev.momohub.mixin;

import dev.momohub.account.runtime.Accounts;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(JoinMultiplayerScreen.class)
abstract class AccountButtonMixin extends Screen {
    protected AccountButtonMixin(Component title) { super(title); }

    @Inject(method="init", at=@At("TAIL"))
    private void momohub$accounts(CallbackInfo ci) {
        addRenderableWidget(Button.builder(Component.literal("MomoHub · 账号"), b -> Accounts.open(this))
            .bounds(6, 6, 92, 20).build());
    }
}
