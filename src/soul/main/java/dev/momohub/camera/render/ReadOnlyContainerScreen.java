package dev.momohub.camera.render;

import dev.momohub.camera.compat.McCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BlastFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SmokerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Opens vanilla container screens backed by client-side Servux NBT in read-only mode,
 * and supports 1-tick in-place refreshing while the screen remains open.
 */
public final class ReadOnlyContainerScreen {
    private static Screen activeReadOnlyScreen;
    private static @Nullable BlockPos activePrimaryPos;
    private static @Nullable BlockPos activePairedPos;
    private static @Nullable SimpleContainer activeContainer;
    private static @Nullable SimpleContainerData activeFurnaceData;
    private static boolean activePrimaryIsFirstHalf;

    private ReadOnlyContainerScreen() {
    }

    public static boolean isReadOnly(Object screen) {
        return screen != null && screen == activeReadOnlyScreen;
    }

    public static boolean isOpen(Minecraft mc) {
        if (activeReadOnlyScreen == null) {
            return false;
        }
        if (mc == null || McCompat.getScreen(mc) != activeReadOnlyScreen) {
            clearState();
            return false;
        }
        return true;
    }

    public static @Nullable BlockPos getActivePrimaryPos() {
        return activePrimaryPos;
    }

    public static @Nullable BlockPos getActivePairedPos() {
        return activePairedPos;
    }

    public static void clearState() {
        activeReadOnlyScreen = null;
        activePrimaryPos = null;
        activePairedPos = null;
        activeContainer = null;
        activeFurnaceData = null;
        activePrimaryIsFirstHalf = true;
    }

    public static void close(Minecraft mc) {
        clearState();
        if (mc != null) {
            McCompat.setScreen(mc, null);
        }
    }

    public static void open(
            Minecraft mc,
            BlockPos pos,
            @Nullable BlockPos pairedPos,
            CompoundTag nbt,
            @Nullable CompoundTag pairedNbt
    ) {
        if (mc.player == null || mc.level == null || nbt == null) {
            return;
        }

        BlockPos primary = pos.immutable();
        BlockPos paired = pairedPos != null ? pairedPos.immutable() : null;
        if (isOpen(mc) && Objects.equals(activePrimaryPos, primary) && Objects.equals(activePairedPos, paired)) {
            refresh(mc, primary, nbt, pairedNbt);
            return;
        }

        BlockState state = mc.level.getBlockState(primary);
        Block block = state.getBlock();
        Inventory inv = mc.player.getInventory();
        Component title = block.getName().copy().append(Component.translatable("momohub_camera.gui.readonly_suffix"));

        ScreenHandle handle = buildScreen(mc, state, block, inv, title, nbt, pairedNbt);
        if (handle == null) {
            return;
        }
        activeReadOnlyScreen = handle.screen;
        activePrimaryPos = primary;
        activePairedPos = paired;
        activeContainer = handle.container;
        activeFurnaceData = handle.furnaceData;
        activePrimaryIsFirstHalf = handle.primaryIsFirstHalf;
        McCompat.setScreen(mc, handle.screen);
    }

    public static void refresh(
            Minecraft mc,
            BlockPos primaryPos,
            @Nullable CompoundTag nbt,
            @Nullable CompoundTag pairedNbt
    ) {
        if (!isOpen(mc) || mc.level == null || activeContainer == null || nbt == null) {
            return;
        }
        if (!Objects.equals(activePrimaryPos, primaryPos)) {
            return;
        }

        if (activePairedPos != null) {
            if (pairedNbt == null) {
                return;
            }
            CompoundTag topNbt = activePrimaryIsFirstHalf ? nbt : pairedNbt;
            CompoundTag bottomNbt = activePrimaryIsFirstHalf ? pairedNbt : nbt;
            fillContainer(mc, topNbt, activeContainer, 0, 27);
            fillContainer(mc, bottomNbt, activeContainer, 27, 27);
        } else {
            fillContainer(mc, nbt, activeContainer, 0, activeContainer.getContainerSize());
        }

        if (activeFurnaceData != null) {
            updateFurnaceData(activeFurnaceData, nbt);
        }
    }

    private static @Nullable ScreenHandle buildScreen(
            Minecraft mc,
            BlockState state,
            Block block,
            Inventory inv,
            Component title,
            CompoundTag nbt,
            @Nullable CompoundTag pairedNbt
    ) {
        if (block instanceof ShulkerBoxBlock) {
            SimpleContainer container = loadContainer(mc, nbt, 27);
            return new ScreenHandle(new ShulkerBoxScreen(new ShulkerBoxMenu(0, inv, container), inv, title), container, null, true);
        }
        if (block instanceof ChestBlock) {
            if (pairedNbt != null) {
                boolean clickedFirst = ChestBlock.getBlockType(state) == DoubleBlockCombiner.BlockType.FIRST;
                CompoundTag topNbt = clickedFirst ? nbt : pairedNbt;
                CompoundTag bottomNbt = clickedFirst ? pairedNbt : nbt;
                SimpleContainer container = new SimpleContainer(54);
                fillContainer(mc, topNbt, container, 0, 27);
                fillContainer(mc, bottomNbt, container, 27, 27);
                return new ScreenHandle(new ContainerScreen(ChestMenu.sixRows(0, inv, container), inv, title), container, null, clickedFirst);
            }
            SimpleContainer container = loadContainer(mc, nbt, 27);
            return new ScreenHandle(new ContainerScreen(ChestMenu.threeRows(0, inv, container), inv, title), container, null, true);
        }
        if (block instanceof BarrelBlock) {
            SimpleContainer container = loadContainer(mc, nbt, 27);
            return new ScreenHandle(new ContainerScreen(ChestMenu.threeRows(0, inv, container), inv, title), container, null, true);
        }
        if (block instanceof HopperBlock) {
            SimpleContainer container = loadContainer(mc, nbt, 5);
            return new ScreenHandle(new HopperScreen(new HopperMenu(0, inv, container), inv, title), container, null, true);
        }
        if (block instanceof DispenserBlock) {
            SimpleContainer container = loadContainer(mc, nbt, 9);
            return new ScreenHandle(new DispenserScreen(new DispenserMenu(0, inv, container), inv, title), container, null, true);
        }
        if (block instanceof FurnaceBlock) {
            SimpleContainer container = loadContainer(mc, nbt, 3);
            SimpleContainerData data = createFurnaceData(nbt);
            return new ScreenHandle(new FurnaceScreen(new FurnaceMenu(0, inv, container, data), inv, title), container, data, true);
        }
        if (block instanceof BlastFurnaceBlock) {
            SimpleContainer container = loadContainer(mc, nbt, 3);
            SimpleContainerData data = createFurnaceData(nbt);
            return new ScreenHandle(new BlastFurnaceScreen(new BlastFurnaceMenu(0, inv, container, data), inv, title), container, data, true);
        }
        if (block instanceof SmokerBlock) {
            SimpleContainer container = loadContainer(mc, nbt, 3);
            SimpleContainerData data = createFurnaceData(nbt);
            return new ScreenHandle(new SmokerScreen(new SmokerMenu(0, inv, container, data), inv, title), container, data, true);
        }
        return null;
    }

    private static SimpleContainerData createFurnaceData(CompoundTag nbt) {
        SimpleContainerData data = new SimpleContainerData(AbstractFurnaceMenu.DATA_COUNT);
        updateFurnaceData(data, nbt);
        return data;
    }

    private static void updateFurnaceData(SimpleContainerData data, CompoundTag nbt) {
        data.set(0, nbt.getShortOr("lit_time_remaining", (short) 0));
        data.set(1, nbt.getShortOr("lit_total_time", (short) 0));
        data.set(2, nbt.getShortOr("cooking_time_spent", (short) 0));
        data.set(3, nbt.getShortOr("cooking_total_time", (short) 0));
    }

    private static SimpleContainer loadContainer(Minecraft mc, CompoundTag nbt, int size) {
        SimpleContainer container = new SimpleContainer(size);
        fillContainer(mc, nbt, container, 0, size);
        return container;
    }

    private static void fillContainer(Minecraft mc, CompoundTag nbt, SimpleContainer container, int offset, int size) {
        NonNullList<ItemStack> items = NonNullList.withSize(size, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(
                dev.momohub.camera.compat.McCompat.MC264
                        ? dev.momohub.v264.CameraCompat.input(mc.level.registryAccess(), nbt)
                        : TagValueInput.create(ProblemReporter.DISCARDING, mc.level.registryAccess(), nbt),
                items
        );
        for (int i = 0; i < size; i++) {
            ItemStack next = items.get(i);
            if (!ItemStack.matches(container.getItem(offset + i), next)) {
                container.setItem(offset + i, next);
            }
        }
    }

    private record ScreenHandle(
            Screen screen,
            SimpleContainer container,
            @Nullable SimpleContainerData furnaceData,
            boolean primaryIsFirstHalf
    ) {
    }
}
