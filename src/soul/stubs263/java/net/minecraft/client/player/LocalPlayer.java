package net.minecraft.client.player;

import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.chat.ChatAbilities;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Input;

public class LocalPlayer extends AbstractClientPlayer {
    public LocalPlayer(
            Minecraft minecraft,
            ClientLevel level,
            ClientPacketListener connection,
            StatsCounter stats,
            ClientRecipeBook recipeBook,
            Input input,
            boolean wasSprinting,
            ChatAbilities chatAbilities,
            ItemActivation itemActivation
    ) {
        super(level, null);
    }

    @Override
    public boolean isCreative() {
        return false;
    }

    @Override
    public boolean isSpectator() {
        return false;
    }
}
