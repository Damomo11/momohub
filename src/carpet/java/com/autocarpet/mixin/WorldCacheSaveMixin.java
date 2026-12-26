package com.autocarpet.mixin;

import baritone.cache.WorldData;
import java.util.concurrent.Executor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value=WorldData.class, remap=false)
abstract class WorldCacheSaveMixin {
    // Let the final write finish even when the last client thread exits during a save.
    @Redirect(method="onClose", at=@At(value="INVOKE", target="Ljava/util/concurrent/Executor;execute(Ljava/lang/Runnable;)V"))
    private void momohub$finishSave(Executor pool,Runnable save) {
        Thread.ofPlatform().daemon(false).name("MomoHub-Baritone-Save").start(save);
    }
}
