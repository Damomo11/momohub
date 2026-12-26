package dev.momohub.platform;

import java.util.function.IntFunction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;

/** Shared checks before an automatic container click. Never identify a menu by size alone. */
public final class ContainerGuard {
    private ContainerGuard() {}

    public static boolean barrelTitle(Component title,Component knownName) {
        return knownName!=null ? knownName.equals(title) : Component.translatable("container.barrel").equals(title);
    }

    public static boolean layout(AbstractContainerMenu menu, Inventory inventory) {
        if(!(menu instanceof ShulkerBoxMenu || menu instanceof ChestMenu) || menu.slots.size()!=63) return false;
        var container=menu.getSlot(0).container;
        if(container==inventory || container.getContainerSize()!=27) return false;
        for(int i=0;i<63;i++)
            if(menu.getSlot(i).container!=(i<27?container:inventory)) return false;
        return true;
    }

    public static boolean matchesBox(ItemStack box,IntFunction<ItemStack> slot) {
        var contents=box.get(DataComponents.CONTAINER);
        if(contents==null) return false;
        var expected=NonNullList.withSize(27,ItemStack.EMPTY);
        contents.copyInto(expected);
        for(int i=0;i<27;i++) if(!ItemStack.matches(expected.get(i),slot.apply(i))) return false;
        return true;
    }
}
