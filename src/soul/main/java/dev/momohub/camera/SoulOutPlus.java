package dev.momohub.camera;

import dev.momohub.camera.network.ServuxBlockEntityClient;
import fi.dy.masa.malilib.event.InitializationHandler;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SoulOutPlus implements ClientModInitializer {
    public static final String MOD_ID = "momohub_camera";
    public static final String MOD_NAME = "MomoHub Camera";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    @Override
    public void onInitializeClient() {
        ServuxBlockEntityClient.init();
        InitializationHandler.getInstance().registerInitializationHandler(new InitHandler());
    }
}