package dev.momohub.vault.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** One inventory right-click at a time. Only take keys from the requested box. */
public final class VaultRefill {
    private record Request(LocalPlayer player, int slot, ItemStack box, Item key) {}
    private static Request request;
    private static AbstractContainerMenu opened;
    private static int timeout, retryAfter;

    private VaultRefill() {}

    public static boolean busy() { return request!=null; }

    static void reset() {
        request=null;
        opened=null;
        retryAfter=0;
    }

    static boolean start(Minecraft client,Item key) {
        var player=client.player;
        var inv=player.getInventory();
        if(request!=null || dev.momohub.crossbow.runtime.AxShulkersArrowRefill.busy()
            || player.tickCount<retryAfter || inv.getFreeSlot()<0) return false;
        var menu=player.inventoryMenu;
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) {
            var stack=inv.getItem(i);
            if(stack.getCount()!=1 || !stack.is(ItemTags.SHULKER_BOXES)) continue;
            var c=stack.get(DataComponents.CONTAINER);
            if(c==null || c.nonEmptyItemCopyStream().noneMatch(item->item.is(key))) continue;
            int slot=menu.findSlot(inv,i).orElse(-1);
            if(slot<0 || !menu.getSlot(slot).mayPickup(player)) continue;
            request=new Request(player,i,stack.copy(),key);
            timeout=30;
            client.gameMode.handleContainerInput(menu.containerId,slot,1,ContainerInput.PICKUP,player);
            return true;
        }
        return false;
    }

    public static boolean hide(Minecraft client,Screen screen) {
        if(request==null || opened!=null || client.player!=request.player || client.screen!=null
            || !(screen instanceof AbstractContainerScreen<?> box)) return false;
        var menu=box.getMenu();
        if(menu!=client.player.containerMenu || menu.slots.size()!=63
            || !(menu instanceof ShulkerBoxMenu || menu instanceof ChestMenu)) return false;
        opened=menu;
        timeout=20;
        return true;
    }

    static boolean tick(Minecraft client,boolean enabled) {
        if(request==null) return false;
        var player=client.player;
        if(player!=request.player) { reset(); return true; }
        var menu=player.containerMenu;
        boolean moved=false;
        if(opened==null) {
            if(enabled && menu==player.inventoryMenu && --timeout>0) return true;
            // A vanilla server picks up the box instead of opening it. Restore that exact stack.
            var inv=player.getInventory();
            if(menu==player.inventoryMenu && inv.getItem(request.slot).isEmpty()
                && ItemStack.isSameItemSameComponents(menu.getCarried(),request.box)) {
                menu.findSlot(inv,request.slot).ifPresent(slot->
                    client.gameMode.handleContainerInput(menu.containerId,slot,0,ContainerInput.PICKUP,player));
            }
            if(enabled && timeout<=0)
                client.gui.setOverlayMessage(Component.literal("未打开快捷潜影盒，请检查服务器是否支持"),false);
        } else if(menu==opened) {
            if(enabled && menu.getCarried().isEmpty()) {
                int source=-1;
                for(int i=0;i<27;i++) {
                    var slot=menu.getSlot(i);
                    if(slot.getItem().is(request.key) && slot.mayPickup(player)) { source=i; break; }
                }
                if(source<0 && --timeout>0) return true;
                if(source>=0 && matchesBox(request.box,i->menu.getSlot(i).getItem())) moved=take(client,source);
            }
            player.closeContainer();
        }
        reset();
        retryAfter=player.tickCount+(moved?5:200);
        return true;
    }

    // Quick-open servers may use an ordinary chest menu. Check the snapshot before moving anything.
    static boolean matchesBox(ItemStack box,java.util.function.IntFunction<ItemStack> slot) {
        var contents=box.get(DataComponents.CONTAINER);
        if(contents==null) return false;
        var expected=NonNullList.withSize(27,ItemStack.EMPTY);
        contents.copyInto(expected);
        for(int i=0;i<27;i++) if(!ItemStack.matches(expected.get(i),slot.apply(i))) return false;
        return true;
    }

    private static boolean take(Minecraft client,int source) {
        var player=client.player;
        var inv=player.getInventory();
        // Reserve the original box's slot even when the server hides it while open.
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) {
            if(i==request.slot || !inv.getItem(i).isEmpty()) continue;
            int dest=opened.findSlot(inv,i).orElse(-1);
            if(dest<27 || !opened.getSlot(dest).mayPlace(opened.getSlot(source).getItem())) continue;
            client.gameMode.handleContainerInput(opened.containerId,source,0,ContainerInput.PICKUP,player);
            if(opened.getCarried().is(request.key))
                client.gameMode.handleContainerInput(opened.containerId,dest,0,ContainerInput.PICKUP,player);
            if(!opened.getCarried().isEmpty())
                client.gameMode.handleContainerInput(opened.containerId,source,0,ContainerInput.PICKUP,player);
            return inv.getItem(i).is(request.key);
        }
        return false;
    }
}
