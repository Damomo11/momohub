package dev.momohub.camera.interaction;

import dev.momohub.camera.network.ServuxBlockEntityClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Triggers Servux read-only preview when right-clicking a supported container
 * that is lid-blocked (shulker/chest) or outside the body's server reach.
 */
public final class ContainerPreview {
    private ContainerPreview() {
    }

    public static boolean tryOpenReadOnly(Minecraft client, LocalPlayer player, BlockHitResult hit) {
        if (!SoulInteractionHandler.isActive(client) || client.level == null || SoulSneak.shouldSneakPlace(client)) {
            return false;
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = client.level.getBlockState(pos);
        Block block = state.getBlock();
        if (!isSupportedContainer(block)) {
            return false;
        }

        BlockPos pairedPos = null;
        boolean blocked = false;
        if (block instanceof ShulkerBoxBlock) {
            boolean alreadyOpen = client.level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity be
                    && be.getAnimationStatus() != ShulkerBoxBlockEntity.AnimationStatus.CLOSED;
            blocked = !alreadyOpen && !client.level.noCollision(
                    Shulker.getProgressDeltaAabb(1.0F, state.getValue(ShulkerBoxBlock.FACING), 0.0F, 0.5F, Vec3.atBottomCenterOf(pos))
                            .deflate(1.0E-6)
            );
        } else if (block instanceof ChestBlock) {
            blocked = ChestBlock.isChestBlockedAt(client.level, pos);
            if (state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                pairedPos = pos.relative(ChestBlock.getConnectedDirection(state));
                blocked = blocked || ChestBlock.isChestBlockedAt(client.level, pairedPos);
            }
        }

        boolean outOfRange = !player.isWithinBlockInteractionRange(pos, 1.0);
        if (!blocked && !outOfRange) {
            return false;
        }
        ServuxBlockEntityClient.requestAndOpenContainer(pos, pairedPos);
        return true;
    }

    private static boolean isSupportedContainer(Block block) {
        return block instanceof ShulkerBoxBlock
                || block instanceof ChestBlock
                || block instanceof BarrelBlock
                || block instanceof HopperBlock
                || block instanceof DispenserBlock
                || block instanceof AbstractFurnaceBlock;
    }
}
