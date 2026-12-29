package dev.momohub.soul;

import static dev.momohub.Texts.t;

public final class SoulOptions {
    public int speed=70, health=40, place=9, destroy=9, entity=6, crosshair;
    public transient java.util.function.BooleanSupplier controlScroll=()->false;
    public boolean cameraInertia=true, rememberCameraPos, entityInteract=true, autoReturnOnDamage=true;
    public transient java.util.function.Supplier<String> reachLabel=()->t("store.join_for_reach","进入世界后读取");
    public boolean autoReach=true;
    public boolean autoRaiseReach, placement=true, shiftPassthrough=true;
    public boolean showBody=true, showHand, showHotbar=true, showStatusBars=true, clearVision=true;
    public static final boolean conflictGuard=true, respectServerCap=true, vanillaRateLimit=true, waitServerHead=true;

    public void normalize() {
        if(autoRaiseReach) autoReach=false;
        speed=Math.clamp(speed,5,1000);
        health=Math.clamp(health,1,80);
        place=Math.clamp(place,1,128);
        destroy=Math.clamp(destroy,1,128);
        entity=Math.clamp(entity,1,128);
        crosshair=Math.clamp(crosshair,0,2);
    }
}
