package dev.momohub.camera.mixin;

import dev.momohub.camera.render.ReadOnlyContainerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class MixinAbstractContainerScreen {

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$blockReadOnlySlotClick(Slot slot, int slotId, int mouseButton, ContainerInput type, CallbackInfo ci) {
        if (ReadOnlyContainerScreen.isReadOnly(this)) {
            ci.cancel();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$blockReadOnlyMouseClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (ReadOnlyContainerScreen.isReadOnly(this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$blockReadOnlyMouseRelease(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (ReadOnlyContainerScreen.isReadOnly(this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$blockReadOnlyMouseDrag(MouseButtonEvent event, double deltaX, double deltaY, CallbackInfoReturnable<Boolean> cir) {
        if (ReadOnlyContainerScreen.isReadOnly(this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "checkHotbarKeyPressed", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$blockReadOnlyHotbarKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (ReadOnlyContainerScreen.isReadOnly(this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$closeReadOnlyWithoutPacket(CallbackInfo ci) {
        if (ReadOnlyContainerScreen.isReadOnly(this)) {
            ReadOnlyContainerScreen.close(Minecraft.getInstance());
            ci.cancel();
        }
    }
}
