package net.minecraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.resources.Identifier;

public class ScreenEffectRenderer {
    private static void submitBlockSprite(
            Identifier atlasLocation,
            float u0,
            float v0,
            float u1,
            float v1,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int color
    ) {
    }

    private static void submitWater(
            PlayerRenderState.WaterOverlay waterOverlay,
            PoseStack poseStack,
            SubmitNodeCollector collector
    ) {
    }
}
