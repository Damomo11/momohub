package dev.momohub.camera.interaction;

import dev.momohub.camera.config.Configs;
import dev.momohub.camera.enums.PlacementProtocol;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Encodes target BlockState orientation and properties into hitResult.x for
 * Servux (V3) or Carpet (V2) accurate placement protocols.
 */
public final class PlacementEncoder {
    private static final Set<Property<?>> V3_PROPERTIES_WITHOUT_DIRECTION = Set.of(
            BlockStateProperties.INVERTED,
            BlockStateProperties.OPEN,
            BlockStateProperties.BELL_ATTACHMENT,
            BlockStateProperties.AXIS,
            BlockStateProperties.DOUBLE_BLOCK_HALF,
            BlockStateProperties.ATTACH_FACE,
            BlockStateProperties.CHEST_TYPE,
            BlockStateProperties.MODE_COMPARATOR,
            BlockStateProperties.DOOR_HINGE,
            BlockStateProperties.FACING,
            BlockStateProperties.FACING_HOPPER,
            BlockStateProperties.HORIZONTAL_FACING,
            BlockStateProperties.ORIENTATION,
            BlockStateProperties.RAIL_SHAPE,
            BlockStateProperties.RAIL_SHAPE_STRAIGHT,
            BlockStateProperties.SLAB_TYPE,
            BlockStateProperties.STAIRS_SHAPE,
            BlockStateProperties.DELAY,
            BlockStateProperties.BITES,
            BlockStateProperties.NOTE,
            BlockStateProperties.ROTATION_16
    );

    private PlacementEncoder() {
    }

    public static BlockHitResult encode(Minecraft client, InteractionHand hand, BlockHitResult hitResult) {
        if (!SoulInteractionHandler.isActive(client) || client.player == null) {
            return hitResult;
        }
        if (Math.abs(hitResult.getLocation().x - hitResult.getBlockPos().getX() - 0.5D) > 1.0D) {
            return hitResult;
        }

        PlacementProtocol protocol = resolveActiveProtocol();
        if (protocol == PlacementProtocol.OFF) {
            return hitResult;
        }

        ItemStack stack = client.player.getItemInHand(hand);
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return hitResult;
        }

        BlockPlaceContext context = new BlockPlaceContext(client.player, hand, stack, hitResult);
        BlockState targetState = blockItem.getBlock().getStateForPlacement(context);
        if (targetState == null) {
            return hitResult;
        }

        BlockPos placementPos = context.getClickedPos();
        if (protocol == PlacementProtocol.V3) {
            Integer protocolValue = encodeV3(targetState);
            if (protocolValue == null) {
                return hitResult;
            }
            Vec3 encodedPos = new Vec3(
                    placementPos.getX() + 2.25D + protocolValue,
                    hitResult.getLocation().y,
                    hitResult.getLocation().z
            );
            return new BlockHitResult(encodedPos, hitResult.getDirection(), hitResult.getBlockPos(), hitResult.isInside());
        }

        Optional<Property<?>> dirProp = firstDirectionProperty(targetState);
        if (dirProp.isEmpty()) {
            return hitResult;
        }
        Direction facing = (Direction) targetState.getValue(dirProp.get());
        Vec3 encodedPos = new Vec3(
                placementPos.getX() + 2.0D + facing.get3DDataValue() * 2,
                hitResult.getLocation().y,
                hitResult.getLocation().z
        );
        return new BlockHitResult(encodedPos, hitResult.getDirection(), hitResult.getBlockPos(), hitResult.isInside());
    }

    private static PlacementProtocol resolveActiveProtocol() {
        PlacementProtocol configured = (PlacementProtocol) (Configs.options.placement ? PlacementProtocol.AUTO : PlacementProtocol.OFF);
        if (configured != PlacementProtocol.AUTO) {
            return configured;
        }
        // Only auto-encode when Tweakeroo confirms the server negotiated accurate placement.
        // Never infer accurate placement from servux:entity_data alone, or vanilla servers will drop packets.
        try {
            Class<?> generic = Class.forName("fi.dy.masa.tweakeroo.config.Configs$Generic");
            Object protocolConfig = generic.getField("ACCURATE_PLACEMENT_PROTOCOL").get(null);
            if (!Boolean.TRUE.equals(protocolConfig.getClass().getMethod("getBooleanValue").invoke(protocolConfig))) {
                return PlacementProtocol.OFF;
            }
            Class<?> handler = Class.forName("fi.dy.masa.tweakeroo.tweaks.PlacementHandler");
            Object protocol = handler.getMethod("getEffectiveProtocolVersion").invoke(null);
            if (protocol instanceof Enum<?> value) {
                if ("V3".equals(value.name())) {
                    return PlacementProtocol.V3;
                }
                if ("V2".equals(value.name())) {
                    return PlacementProtocol.V2;
                }
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        return PlacementProtocol.OFF;
    }

    private static Optional<Property<?>> firstDirectionProperty(BlockState state) {
        return state.getProperties().stream()
                .filter(property -> property.getValueClass() == Direction.class)
                .findFirst();
    }

    private static Integer encodeV3(BlockState state) {
        Optional<Property<?>> directionProperty = firstDirectionProperty(state);
        int protocolValue = 0;
        int shift;
        if (directionProperty.isPresent()) {
            protocolValue = ((Direction) state.getValue(directionProperty.get())).get3DDataValue() << 1;
            shift = 4;
        } else {
            shift = 1;
        }

        List<Property<?>> properties = new ArrayList<>(state.getProperties());
        properties.sort(Comparator.comparing(Property::getName));
        boolean encoded = directionProperty.isPresent();
        for (Property<?> property : properties) {
            if (directionProperty.isPresent() && property.equals(directionProperty.get())) {
                continue;
            }
            if (!V3_PROPERTIES_WITHOUT_DIRECTION.contains(property)) {
                continue;
            }
            protocolValue |= getSortedValueIndex(state, property) << shift;
            shift += Mth.ceillog2(property.getPossibleValues().size());
            encoded = true;
        }
        return encoded ? protocolValue : null;
    }

    private static <T extends Comparable<T>> int getSortedValueIndex(BlockState state, Property<T> property) {
        List<T> values = new ArrayList<>(property.getPossibleValues());
        values.sort(Comparable::compareTo);
        return values.indexOf(state.getValue(property));
    }
}
