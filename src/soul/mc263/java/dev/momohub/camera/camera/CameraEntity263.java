package dev.momohub.camera.camera;

import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.chat.ChatAbilities;
import net.minecraft.client.player.ItemActivation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Input;

/**
 * Camera entity for Minecraft 26.3 (9-argument {@link LocalPlayer} constructor with {@link ItemActivation}).
 */
public class CameraEntity263 extends LocalPlayer implements SoulCameraEntity {
    public CameraEntity263(Minecraft minecraft, ClientLevel level, ClientPacketListener connection,
                           StatsCounter stats, ClientRecipeBook recipeBook,
                           Input input, ChatAbilities chatAbilities) {
        super(minecraft, level, connection, stats, recipeBook, input, false, chatAbilities, new ItemActivation());
        CameraEntityLogic.initializeCamera(this, level);
    }

    @Override
    public boolean isSpectator() {
        return true;
    }
}
