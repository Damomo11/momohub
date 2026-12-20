package dev.momohub.camera.render;

import dev.momohub.camera.camera.CameraState;
import fi.dy.masa.malilib.interfaces.IRenderer;
import fi.dy.masa.malilib.render.GuiContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.util.profiling.ProfilerFiller;

public class ReachHudRenderer implements IRenderer {

    @Override
    public void onExtractGuiOverlayPost(GuiContext context, float partialTicks, ProfilerFiller profiler) {
        if (!CameraState.isActive()) {
            return;
        }
        Minecraft mc = context.mc();
        if (mc.player == null) {
            return;
        }

        Font font = context.fontRenderer();
        context.drawString(font, HudCache.SOUL_BADGE, 8, 8, 0xFFFFFF);
    }
}
