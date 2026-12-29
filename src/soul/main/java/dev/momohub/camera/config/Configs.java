package dev.momohub.camera.config;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.movement.BodyWalkController;
import dev.momohub.soul.SoulEngine;
import dev.momohub.soul.SoulOptions;
import static dev.momohub.Texts.t;

public final class Configs implements SoulEngine {
    public static SoulOptions options=new SoulOptions();
    public static boolean snapHeld;
    private static Runnable save=()->{};
    private static long saveAt;

    public void configure(SoulOptions settings, Runnable persist) {
        options=settings;
        settings.reachLabel=()->{
            var player=net.minecraft.client.Minecraft.getInstance().player;
            return player==null?t("store.join_for_reach","进入世界后读取"):
                t("soul.reach","方块 %s 格 · 实体 %s 格",decimal(player.blockInteractionRange()),decimal(player.entityInteractionRange()));
        };
        save=persist;
    }
    private static String decimal(double value) { return String.format(java.util.Locale.ROOT,"%.2f",value); }
    public static void setSpeed(double value) {
        options.speed=(int)Math.round(value*100);
        saveAt=System.nanoTime()+350_000_000L;
    }
    public boolean active() { return CameraState.isActive(); }
    public void toggle() { CameraState.toggle(); }
    public void input(boolean snap, boolean home, boolean walk) {
        snapHeld=snap && active();
        if (active() && home) CameraState.teleportToBody();
        if (active() && walk) BodyWalkController.toggle();
        if (saveAt!=0 && System.nanoTime()-saveAt>=0) { saveAt=0; save.run(); }
    }
    public void disconnect() {
        snapHeld=false;
        CameraState.forceRemove();
    }
}
