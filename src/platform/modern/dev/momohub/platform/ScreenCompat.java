package dev.momohub.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;

public final class ScreenCompat {
    private ScreenCompat() {}

    public static Screen current(Minecraft client) { return client.gui.screen(); }
    public static void set(Minecraft client,Screen screen) { client.gui.setScreen(screen); }
    public static Camera camera(GameRenderer renderer) { return renderer.mainCamera(); }
    public static boolean hidden(Minecraft client) { return client.gui.hud.isHidden(); }
    public static void overlay(Minecraft client,Component message,boolean animate) {
        client.gui.hud.setOverlayMessage(message,animate);
    }
}
