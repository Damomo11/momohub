package dev.momohub.camera.mixin;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.camera.DummyMovementInput;
import dev.momohub.camera.camera.SoulCameraEntity;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayer {
    @Unique
    private final DummyMovementInput momohub_camera$dummyInput = new DummyMovementInput();
    @Unique
    private ClientInput momohub_camera$realInput;

    @Inject(method = "tick", at = @At("HEAD"))
    private void momohub_camera$onTickHead(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (!(self instanceof SoulCameraEntity) && CameraState.isActive()) {
            CameraState.movementTick();
            if (this.momohub_camera$realInput == null) {
                this.momohub_camera$realInput = self.input;
                self.input = this.momohub_camera$dummyInput;
            }
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void momohub_camera$onTickTail(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (this.momohub_camera$realInput != null) {
            if (self.input == this.momohub_camera$dummyInput) {
                self.input = this.momohub_camera$realInput;
            }
            this.momohub_camera$realInput = null;
        }
        if (!(self instanceof SoulCameraEntity) && CameraState.isActive()) {
            // Keep body hand-bob tracking locked to current view angles to prevent 20Hz lerp jitter.
            self.xBob = self.xBobO = self.getXRot();
            self.yBob = self.yBobO = self.getYRot();
        }
    }

    @Inject(method = "isControlledCamera", at = @At("HEAD"), cancellable = true)
    private void momohub_camera$keepPlayerControlled(CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof SoulCameraEntity)
                && CameraState.isActive()
                && CameraState.originalCameraWasPlayer()) {
            cir.setReturnValue(true);
        }
    }
}
