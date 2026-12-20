package dev.momohub.trade.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MerchantMenu;

public final class InventoryDropper {
    private InventoryDropper() {}

    public static void keepOnlyOne(Item item) {
        Minecraft client=Minecraft.getInstance();
        LocalPlayer player=client.player;
        MultiPlayerGameMode gameMode=client.gameMode;
        if(player==null || gameMode==null || player.isSpectator()) return;
        var menu=player.containerMenu;
        if((menu!=player.inventoryMenu && !(menu instanceof MerchantMenu)) || !menu.getCarried().isEmpty()) return;
        Inventory inv=player.getInventory();
        // Only touch the hotbar and backpack. The slot numbering differs in a merchant screen.
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) {
            ItemStack stack=inv.getItem(i);
            if(stack.isEmpty() || stack.getItem()!=item) continue;
            int slot=menu.findSlot(inv,i).orElse(-1);
            if(slot<0 || !menu.getSlot(slot).mayPickup(player)) continue;
            for(int n=stack.getCount()-1;n>0 && player.containerMenu==menu;n--) {
                ItemStack current=inv.getItem(i);
                if(current.getItem()!=item || current.getCount()<=1) break;
                gameMode.handleContainerInput(menu.containerId,slot,0,ContainerInput.THROW,player);
            }
        }
    }
}
