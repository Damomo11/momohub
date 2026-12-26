package dev.momohub.platform;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;

public final class InventoryCompat {
    private InventoryCompat() {}

    public static void pickup(MultiPlayerGameMode mode,int id,int slot,int button,Player player) {
        mode.handleInventoryMouseClick(id,slot,button,ClickType.PICKUP,player);
    }

    public static void swap(MultiPlayerGameMode mode,int id,int slot,int hand,Player player) {
        mode.handleInventoryMouseClick(id,slot,hand,ClickType.SWAP,player);
    }

    public static void drop(MultiPlayerGameMode mode,int id,int slot,int button,Player player) {
        mode.handleInventoryMouseClick(id,slot,button,ClickType.THROW,player);
    }

    public static void interact(MultiPlayerGameMode mode,LocalPlayer player,Entity target) {
        mode.interact(player,target,InteractionHand.MAIN_HAND);
    }
}
