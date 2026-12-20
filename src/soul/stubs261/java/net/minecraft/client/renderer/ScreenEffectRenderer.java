package net.minecraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

public class ScreenEffectRenderer {
    private static BlockState getViewBlockingState(Player player) {
        return null;
    }

    private static void renderWater(Minecraft mc, PoseStack poseStack, MultiBufferSource bufferSource) {
    }
}
