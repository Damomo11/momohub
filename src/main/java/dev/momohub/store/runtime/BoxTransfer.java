package dev.momohub.store.runtime;

import static dev.momohub.Texts.t;

import dev.momohub.platform.InventoryCompat;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** A single loan from one barrel. Only the originally reserved backpack slot may be returned. */
final class BoxTransfer {
    enum Phase { OPEN, WAIT, EXTRACT, RETURN, VERIFY }
    final Stock item;
    final int playerSlot,barrelSlot,initial,limit;
    final ItemStack box;
    Phase phase=Phase.OPEN;
    int extracted,wait;
    String error="";
    AbstractContainerMenu clickMenu;
    private ItemStack returned;

    private BoxTransfer(Stock key,int slot,int source,ItemStack stack,int have,int amount) {
        item=key; playerSlot=slot; barrelSlot=source; box=stack.copy(); initial=have; limit=amount;
    }
    private static void click(Minecraft client,AbstractContainerMenu menu,int slot,int button) {
        InventoryCompat.pickup(client.gameMode,menu.containerId,slot,button,client.player);
    }
    static BoxTransfer take(Minecraft client,AbstractContainerMenu menu,Stock item,int wanted) {
        var inv=client.player.getInventory();
        int spare=inv.getFreeSlot();
        int capacity=item.player(inv,true)-item.sample().getMaxStackSize();
        if(spare<0 || capacity<=0 || !menu.getCarried().isEmpty()) return null;
        int dest=menu.findSlot(inv,spare).orElse(-1);
        if(dest<27) return null;
        for(int i=0;i<27;i++) {
            var stack=menu.getSlot(i).getItem();
            int have=item.count(Stock.contents(stack));
            if(have==0 || stack.getCount()!=1 || !menu.getSlot(i).mayPickup(client.player)) continue;
            var tx=new BoxTransfer(item,spare,i,stack,have,Math.min(wanted,Math.min(have,capacity)));
            click(client,menu,i,0);
            if(!menu.getCarried().isEmpty()) click(client,menu,dest,0);
            if(!menu.getCarried().isEmpty()) click(client,menu,i,0);
            return tx;
        }
        return null;
    }
    boolean open(Minecraft client,AbstractContainerMenu menu) {
        var inv=client.player.getInventory();
        int i=menu.findSlot(inv,playerSlot).orElse(-1);
        if(client.player.containerMenu!=menu || i<0 || !menu.getCarried().isEmpty()
            || !ItemStack.isSameItemSameComponents(inv.getItem(playerSlot),box)) return false;
        clickMenu=menu;
        phase=Phase.WAIT;
        click(client,menu,i,1);
        return true;
    }
    boolean rollbackClick(Minecraft client) {
        var player=client.player;
        if(player==null || phase!=Phase.WAIT) return false;
        var inv=player.getInventory();
        var menu=player.containerMenu;
        if(menu!=clickMenu && menu!=player.inventoryMenu) return false;
        if(inv.getItem(playerSlot).isEmpty() && ItemStack.isSameItemSameComponents(menu.getCarried(),box))
            menu.findSlot(inv,playerSlot).ifPresent(i->click(client,menu,i,0));
        return menu.getCarried().isEmpty() && ItemStack.isSameItemSameComponents(inv.getItem(playerSlot),box);
    }
    boolean extract(Minecraft client,AbstractContainerMenu menu) {
        if(!menu.getCarried().isEmpty() || item.count(Stock.read(menu))!=initial-extracted) {
            error=t("ui.unexpected_shulker_contents","盒内物品不符"); return true;
        }
        int reserved=menu.findSlot(client.player.getInventory(),playerSlot).orElse(-1);
        if(reserved<27) { error=t("ui.unexpected_shulker_box_slot","盒子槽位异常"); return true; }
        int n=new BarrelTransfer(client,menu,item,false).move(limit-extracted,reserved);
        if(n<=0) { error=t("ui.can_t_continue_withdrawal","无法继续取货"); return true; }
        extracted+=n;
        return extracted>=limit;
    }
    private Map<Stock,Integer> packed(ItemStack stack) {
        Map<Stock,Integer> data=new HashMap<>();
        for(var part:Stock.contents(stack)) data.merge(new Stock(part),part.getCount(),Integer::sum);
        return data;
    }
    boolean putBack(Minecraft client,AbstractContainerMenu menu) {
        var inv=client.player.getInventory();
        var stack=inv.getItem(playerSlot);
        if(!ItemStack.isSameItem(stack,box) || stack.getCount()!=1 || !menu.getCarried().isEmpty()) return false;
        var expected=packed(box);
        if(extracted==initial) expected.remove(item); else expected.put(item,initial-extracted);
        if(!expected.equals(packed(stack))) return false;
        int source=menu.findSlot(inv,playerSlot).orElse(-1);
        int dest=barrelSlot;
        if(!menu.getSlot(dest).getItem().isEmpty()) {
            dest=0;
            while(dest<27 && !menu.getSlot(dest).getItem().isEmpty()) dest++;
        }
        if(source<27 || dest>=27 || !menu.getSlot(dest).mayPlace(stack)) return false;
        returned=stack.copy();
        click(client,menu,source,0);
        if(!menu.getCarried().isEmpty()) click(client,menu,dest,0);
        if(!menu.getCarried().isEmpty()) click(client,menu,source,0);
        if(!inv.getItem(playerSlot).isEmpty()) return false;
        phase=Phase.VERIFY;
        return true;
    }
    boolean verified(Minecraft client,List<ItemStack> stacks) {
        return client.player.getInventory().getItem(playerSlot).isEmpty()
            && stacks.stream().anyMatch(s->ItemStack.isSameItemSameComponents(returned,s));
    }
}
