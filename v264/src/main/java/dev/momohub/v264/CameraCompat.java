package dev.momohub.v264;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;

public final class CameraCompat {
    private CameraCompat() {}

    public static boolean canPlace(LiquidBlockContainer container, LivingEntity player, BlockGetter level,
                                   BlockPos pos, BlockState state, Fluid fluid) {
        return container.canPlaceLiquid(player, level, pos, state, fluid.defaultFluidState());
    }

    public static ValueInput input(HolderLookup.Provider registries, CompoundTag tag) {
        return TagValueInput.create(ProblemReporter.DISCARDING, registries, tag);
    }

    public static boolean hasAttributeCommand(ClientPacketListener connection) {
        var parsed = connection.commandSuggestions().parse("attribute", connection.getSuggestionsProvider());
        return !parsed.parseResults().getContext().getNodes().isEmpty();
    }
}
