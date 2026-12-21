package dev.momohub.store.runtime;

import java.util.*;
import dev.momohub.shulker.ShulkerCompat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.NonNullList;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;

/** Only the warehouse grouping key ignores the quick-open marker on shulker boxes. */
final class Stock {
    private final ItemStack sample;
    private final boolean shulker;
    private final int hash;
    Stock(ItemStack stack) {
        sample=stack.copyWithCount(1);
        shulker=box(sample);
        hash=shulker?31*sample.getItem().hashCode()+ShulkerCompat.componentsHash(sample.getComponents()):
            ItemStack.hashItemAndComponents(sample);
    }
    ItemStack sample() { return sample; }
    @Override public int hashCode() { return hash; }
    @Override public boolean equals(Object other) { return other instanceof Stock s && matches(s.sample); }
    boolean matches(ItemStack stack) {
        return shulker ? !stack.isEmpty() && sample.getItem()==stack.getItem()
            && ShulkerCompat.sameComponents(sample.getComponents(),stack.getComponents()):
            ItemStack.isSameItemSameComponents(sample,stack);
    }
    int perBox() { return 27*sample.getMaxStackSize(); }
    boolean fullBox(ItemStack stack) {
        return box(stack) && full(contents(stack));
    }
    boolean full(List<ItemStack> inside) {
        if(inside.size()!=27) return false;
        for(var s:inside) if(s.getCount()!=sample.getMaxStackSize() || !matches(s)) return false;
        return true;
    }
    static int freeSlots(Inventory inv) {
        int free=0;
        for(int i=0;i<36;i++) if(inv.getItem(i).isEmpty()) free++;
        return free;
    }

    int room(ItemStack stack) {
        if(stack.isEmpty()) return sample.getMaxStackSize();
        return ItemStack.isSameItemSameComponents(sample,stack)?Math.max(0,sample.getMaxStackSize()-stack.getCount()):0;
    }
    int count(List<ItemStack> stacks) {
        int sum=0;
        for(ItemStack s:stacks) if(matches(s)) sum+=s.getCount();
        return sum;
    }
    int capacity(List<ItemStack> stacks) {
        int sum=(27-stacks.size())*sample.getMaxStackSize();
        for(ItemStack s:stacks) sum+=room(s);
        return sum;
    }
    int player(Inventory inv,boolean capacity) {
        int total=0;
        for(int i=0;i<36;i++) {
            ItemStack s=inv.getItem(i);
            total+=capacity?room(s):matches(s)?s.getCount():0;
        }
        return total;
    }
    static boolean box(ItemStack stack) { return stack.is(ItemTags.SHULKER_BOXES); }
    static List<ItemStack> contents(ItemStack stack) {
        if(!box(stack)) return List.of();
        var c=stack.get(DataComponents.CONTAINER);
        if(c==null) return List.of();
        return c.nonEmptyItemCopyStream().toList();
    }
    static List<ItemStack> slots(ItemStack stack) {
        var slots=NonNullList.withSize(27,ItemStack.EMPTY);
        var contents=stack.get(DataComponents.CONTAINER);
        if(contents!=null) contents.copyInto(slots);
        return slots;
    }
    static List<ItemStack> read(AbstractContainerMenu menu) {
        var stacks=new ArrayList<ItemStack>();
        for(int i=0;i<27;i++) {
            var s=menu.getSlot(i).getItem();
            if(!s.isEmpty()) stacks.add(s.copy());
        }
        return List.copyOf(stacks);
    }
}
