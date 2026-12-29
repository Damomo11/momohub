package dev.momohub.mixin;

import dev.momohub.store.runtime.StoreClient;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
abstract class StoreWalkInputMixin extends ClientInput {
    @Inject(method="tick",at=@At("RETURN"))
    private void momohub$walk(CallbackInfo ci) {
        var movement=StoreClient.walkInput();
        if(movement==null) return;
        this.moveVector=movement;
        this.keyPresses=new Input(movement.y>0,movement.y<0,movement.x>0,movement.x<0,StoreClient.walkJump(),false,false);
    }
}
