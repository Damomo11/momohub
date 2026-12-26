package com.autocarpet.mixin;

import baritone.Baritone;
import java.util.concurrent.ThreadPoolExecutor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=Baritone.class, remap=false)
abstract class BaritoneWorkerMixin {
    @Shadow @Final private static ThreadPoolExecutor threadPool;

    // Each CachedWorld runs a packer and a periodic saver for the lifetime of the JVM.
    @Inject(method="<clinit>", at=@At("RETURN"))
    private static void momohub$daemonWorkers(CallbackInfo ci) {
        threadPool.setThreadFactory(Thread.ofPlatform().daemon(true).name("MomoHub-Baritone-",1).factory());
    }
}
