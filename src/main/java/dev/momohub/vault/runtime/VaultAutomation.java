package dev.momohub.vault.runtime;

import dev.momohub.vault.VaultOptions;
import dev.momohub.vault.VaultStorage;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class VaultAutomation {
    private record Target(VaultClient.Tracked vault, BlockHitResult hit, Item key, int slot, double distance) {}
    private final Map<BlockPos,Integer> retryAfter=new HashMap<>();
    private LocalPlayer owner;
    private VaultClient.Tracked pending;
    private int deadline, nextScan;
    private boolean usingKey;

    boolean usingKey() { return usingKey; }

    void reset() {
        pending=null;
        owner=null;
        nextScan=0;
        retryAfter.clear();
        VaultRefill.reset();
    }

    void tick(Minecraft client,boolean enabled,VaultOptions options,Collection<VaultClient.Tracked> loaded,VaultStorage storage) {
        var player=client.player;
        if(owner!=player) { reset(); owner=player; }
        if(player==null || client.level==null || client.gameMode==null) return;
        int now=player.tickCount;
        if(pending!=null) {
            var state=pending.entity().getBlockState();
            if(!pending.entity().isRemoved() && state.hasProperty(VaultBlock.STATE)
                && (state.getValue(VaultBlock.STATE)==VaultState.UNLOCKING || state.getValue(VaultBlock.STATE)==VaultState.EJECTING)) {
                storage.exclude(pending.key(),System.currentTimeMillis());
                pending=null;
            } else if(now>=deadline || pending.entity().isRemoved()) {
                retryAfter.put(pending.entity().getBlockPos(),now+100);
                pending=null;
            }
        }
        boolean drop=options.autoDrop && !options.trashItems.isEmpty();
        boolean ready=enabled && (options.autoOpen || drop) && player.isAlive() && !player.isSpectator()
            && client.isWindowActive() && client.screen==null && !client.isPaused()
            && !player.isUsingItem() && !client.options.keyUse.isDown() && !client.options.keyAttack.isDown();
        if(VaultRefill.tick(client,ready && options.autoOpen && options.quickShulker)) return;
        if(!ready || now<nextScan || loaded.isEmpty() || player.containerMenu!=player.inventoryMenu
            || !player.inventoryMenu.getCarried().isEmpty()) return;
        nextScan=now+5;
        retryAfter.values().removeIf(until->until<=now);
        Vec3 eye=player.getEyePosition();
        double reach=Math.min(options.openRange,player.blockInteractionRange());
        boolean nearby=false;
        Target normal=null,ominous=null;
        for(var vault:loaded) {
            if(vault.entity().isRemoved()) continue;
            var pos=vault.entity().getBlockPos();
            if(!pos.closerToCenterThan(eye,options.openRange+1)) continue;
            if(new AABB(pos).distanceToSqr(eye)>options.openRange*options.openRange) continue;
            nearby=true;
            if(!options.autoOpen || pending!=null || storage.isExcluded(vault.key()) || retryAfter.containsKey(pos)) continue;
            var state=vault.entity().getBlockState();
            if(!state.hasProperty(VaultBlock.STATE) || state.getValue(VaultBlock.STATE)!=VaultState.ACTIVE) continue;
            boolean dark=VaultClient.isOminous(state);
            if(!options.accepts(dark)) continue;
            var hit=client.level.clip(new ClipContext(eye,Vec3.atCenterOf(pos),
                ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
            double distance=hit.getLocation().distanceToSqr(eye);
            if(hit.getType()!=HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos) || distance>reach*reach) continue;
            Target previous=dark?ominous:normal;
            if(previous!=null && previous.distance<=distance) continue;
            Item key=requiredKey(dark);
            var candidate=new Target(vault,hit,key,findKey(player,key),distance);
            if(dark) ominous=candidate;
            else normal=candidate;
        }
        Target first=normal,second=ominous;
        if(first==null || (second!=null && second.distance<first.distance)) { first=ominous; second=normal; }
        if(first!=null && first.slot>=0) use(client,first);
        else if(second!=null && second.slot>=0) use(client,second);
        else if(first!=null && options.quickShulker && (VaultRefill.start(client,first.key)
            || (second!=null && VaultRefill.start(client,second.key)))) return;
        else if(drop && nearby) dropOne(client,options);
    }

    static Item requiredKey(boolean ominous) {
        return ominous?Items.OMINOUS_TRIAL_KEY:Items.TRIAL_KEY;
    }

    private static int findKey(LocalPlayer player,Item key) {
        var inv=player.getInventory();
        if(player.getMainHandItem().is(key)) return inv.getSelectedSlot();
        if(player.getOffhandItem().is(key)) return Inventory.SLOT_OFFHAND;
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) if(inv.getItem(i).is(key)) return i;
        return -1;
    }

    private void use(Minecraft client,Target target) {
        var player=client.player;
        var inv=player.getInventory();
        var menu=player.inventoryMenu;
        var hand=target.slot==Inventory.SLOT_OFFHAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
        int selected=inv.getSelectedSlot();
        boolean swap=hand==InteractionHand.MAIN_HAND && target.slot!=selected;
        int source=menu.findSlot(inv,target.slot).orElse(-1);
        if(swap) {
            if(source<0 || !menu.getSlot(source).mayPickup(player)) return;
            client.gameMode.handleContainerInput(menu.containerId,source,selected,ContainerInput.SWAP,player);
        }
        try {
            if(!player.getItemInHand(hand).is(target.key)) return;
            // The use callback fires before the server accepts the key.
            usingKey=true;
            pending=target.vault;
            deadline=player.tickCount+40;
            client.gameMode.useItemOn(player,hand,target.hit);
        } finally {
            usingKey=false;
            if(swap && player.containerMenu==menu)
                client.gameMode.handleContainerInput(menu.containerId,source,selected,ContainerInput.SWAP,player);
        }
    }

    static boolean disposable(ItemStack stack,VaultOptions options) {
        if(stack.isEmpty() || stack.is(Items.TRIAL_KEY) || stack.is(Items.OMINOUS_TRIAL_KEY)
            || stack.is(ItemTags.SHULKER_BOXES) || stack.has(DataComponents.CONTAINER)
            || stack.has(DataComponents.CUSTOM_NAME)) return false;
        if(!options.trashItems.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) return false;
        if(stack.is(Items.ENCHANTED_BOOK)) {
            var enchants=stack.get(DataComponents.STORED_ENCHANTMENTS);
            return enchants!=null && !enchants.isEmpty()
                && enchants.keySet().stream().noneMatch(e->e.is(Enchantments.WIND_BURST));
        }
        if(stack.is(Items.TIPPED_ARROW)) {
            var potion=stack.get(DataComponents.POTION_CONTENTS);
            return potion!=null && (potion.is(Potions.POISON) || potion.is(Potions.LONG_POISON)
                || potion.is(Potions.STRONG_POISON));
        }
        return true;
    }

    private static void dropOne(Minecraft client,VaultOptions options) {
        var player=client.player;
        var inv=player.getInventory();
        var menu=player.inventoryMenu;
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) {
            var stack=inv.getItem(i);
            if(i==inv.getSelectedSlot() || !disposable(stack,options)) continue;
            int slot=menu.findSlot(inv,i).orElse(-1);
            if(slot<0 || !menu.getSlot(slot).mayPickup(player)) continue;
            client.gameMode.handleContainerInput(menu.containerId,slot,1,ContainerInput.THROW,player);
            return;
        }
    }
}
