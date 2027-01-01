package dev.momohub.camera.mixin;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.compat.McCompat;
import dev.momohub.camera.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

@Mixin(MouseHandler.class)
public abstract class MixinMouseHandler {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$handleSoulScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (window != this.minecraft.getWindow().handle() || McCompat.getScreen(this.minecraft) != null) {
            return;
        }
        if (!CameraState.isActive() || this.minecraft.player == null) {
            return;
        }
        if (yOffset == 0 || !Configs.options.controlScroll.getAsBoolean()) return;
        double delta = Math.signum(yOffset) * 0.1D;
        double next = Math.clamp((Configs.options.speed / 100.0) + delta, 0.05D, 10.0D);
        next = Math.round(next * 100.0D) / 100.0D;
        Configs.setSpeed(next);
        this.minecraft.player.sendOverlayMessage(
                Component.translatable("momohub_camera.message.camera_speed", String.format(Locale.ROOT, "%.2f", next))
        );
        ci.cancel();
    }
}
