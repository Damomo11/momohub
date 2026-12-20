package dev.momohub.mixin;

import dev.momohub.ghast.GhastVisibility;
import net.minecraft.client.renderer.entity.state.HappyGhastRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(HappyGhastRenderState.class)
abstract class GhastStateMixin implements GhastVisibility {
    @Unique private boolean momohub$hideModel;

    @Override public boolean momohub$hidden() { return momohub$hideModel; }
    @Override public void momohub$setHidden(boolean hidden) { momohub$hideModel = hidden; }
}
