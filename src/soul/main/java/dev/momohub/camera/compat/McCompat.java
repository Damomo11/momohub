package dev.momohub.camera.compat;

import dev.momohub.camera.SoulOutPlus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Runtime compatibility bridge across Minecraft 26.1 through 26.4.1.
 */
public final class McCompat {
    public static final boolean MC264 = resourceExists("net/minecraft/commands/SuggestionBox.class");
    private static final boolean HAS_LEVEL_EXTRACTOR = resourceExists("net/minecraft/client/renderer/extract/LevelExtractor.class");
    private static final boolean HAS_ITEM_ACTIVATION = resourceExists("net/minecraft/client/player/ItemActivation.class");

    private static final @Nullable MethodHandle GUI_GET_SCREEN;
    private static final @Nullable MethodHandle GUI_SET_SCREEN;
    private static final @Nullable MethodHandle MC_GET_SCREEN;
    private static final @Nullable MethodHandle MC_SET_SCREEN;

    static {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        MethodHandle guiGet = null;
        MethodHandle guiSet = null;
        MethodHandle mcGet = null;
        MethodHandle mcSet = null;

        // 26.2 / 26.3 store active screen on Minecraft.gui
        try {
            Method mGet = Gui.class.getMethod("screen");
            guiGet = lookup.unreflect(mGet);
            Method mSet = Gui.class.getMethod("setScreen", Screen.class);
            guiSet = lookup.unreflect(mSet);
        } catch (Throwable ignored) {
        }

        // 26.1 stores active screen directly on Minecraft
        if (guiGet == null || guiSet == null) {
            try {
                Field fScreen = Minecraft.class.getField("screen");
                mcGet = lookup.unreflectGetter(fScreen);
                Method mSet = Minecraft.class.getMethod("setScreen", Screen.class);
                mcSet = lookup.unreflect(mSet);
            } catch (Throwable t) {
                SoulOutPlus.LOGGER.error("Failed to bind Minecraft screen accessors", t);
            }
        }

        GUI_GET_SCREEN = guiGet;
        GUI_SET_SCREEN = guiSet;
        MC_GET_SCREEN = mcGet;
        MC_SET_SCREEN = mcSet;
    }

    private McCompat() {
    }

    private static boolean resourceExists(String internalPath) {
        ClassLoader loader = McCompat.class.getClassLoader();
        return loader != null && loader.getResource(internalPath) != null;
    }

    public static boolean isMc261() {
        return !HAS_LEVEL_EXTRACTOR;
    }

    public static boolean isMc263() {
        return HAS_ITEM_ACTIVATION;
    }

    public static @Nullable Screen getScreen(@Nullable Minecraft mc) {
        if (mc == null) {
            return null;
        }
        try {
            if (GUI_GET_SCREEN != null) {
                return (Screen) GUI_GET_SCREEN.invoke(mc.gui);
            }
            if (MC_GET_SCREEN != null) {
                return (Screen) MC_GET_SCREEN.invoke(mc);
            }
        } catch (Throwable t) {
            SoulOutPlus.LOGGER.error("Failed to read current screen", t);
        }
        return null;
    }

    public static void setScreen(@Nullable Minecraft mc, @Nullable Screen screen) {
        if (mc == null) {
            return;
        }
        try {
            if (GUI_SET_SCREEN != null) {
                GUI_SET_SCREEN.invoke(mc.gui, screen);
            } else if (MC_SET_SCREEN != null) {
                MC_SET_SCREEN.invoke(mc, screen);
            }
        } catch (Throwable t) {
            SoulOutPlus.LOGGER.error("Failed to set screen", t);
        }
    }
}
