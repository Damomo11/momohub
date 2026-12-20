package dev.momohub.camera;

import dev.momohub.camera.camera.CameraState;
import dev.momohub.camera.interaction.ReachHelper;
import dev.momohub.camera.network.ServuxBlockEntityClient;
import dev.momohub.camera.render.ReachHudRenderer;
import fi.dy.masa.malilib.event.RenderEventHandler;
import fi.dy.masa.malilib.event.TickHandler;
import fi.dy.masa.malilib.interfaces.IClientTickHandler;
import fi.dy.masa.malilib.interfaces.IInitializationHandler;
import net.minecraft.client.Minecraft;
public class InitHandler implements IInitializationHandler {
    private static final ReachHudRenderer RENDERER = new ReachHudRenderer();

    private boolean hadCamera;

    @Override
    public void registerModHandlers() {
        RenderEventHandler.getInstance().registerInGameGuiRenderer(RENDERER);
        TickHandler.getInstance().registerClientTickHandler(new IClientTickHandler() {
            private boolean hadCamera;

    @Override
            public void onClientTick(Minecraft mc) {
                ReachHelper.tick();
                if (CameraState.isActive() || hadCamera) ServuxBlockEntityClient.tick(mc);
                hadCamera=CameraState.isActive();
                CameraState.safetyTick();
                if (mc.player == null || mc.level == null) {
                    CameraState.forceRemove();
                }
            }
        });
    }
}
