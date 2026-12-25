package dev.momohub.mixin;

import dev.momohub.assist.runtime.AssistClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class BeaconBlockMixin {
    @Inject(method="setServerVerifiedBlockState",at=@At("RETURN"))
    private void momohub$confirmPlacement(BlockPos pos,BlockState state,int flags,CallbackInfo ci) {
        AssistClient.confirm(pos,state);
    }
}
