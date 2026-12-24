package dev.momohub.vault.runtime;

import dev.momohub.vault.VaultOptions;
import dev.momohub.vault.VaultStorage;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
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
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.vault.VaultState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class VaultAutomation {
    private record Target(VaultClient.Tracked vault, BlockHitResult hit, Item key, int slot, double distance) {}
    private static final List<AABB> VAULT_SHAPE=List.of(new AABB(BlockPos.ZERO));
    private static final int RETRY_TICKS=8, CONFIRM_TICKS=40;
    private final Map<VaultClient.Tracked,Integer> attempts=new HashMap<>();
    private LocalPlayer owner;
    private int nextDrop;
    private boolean usingKey;

    boolean usingKey() { return usingKey; }

    void reset() {
        owner=null;
        nextDrop=0;
        attempts.clear();
        VaultRefill.reset();
    }

    void tick(Minecraft client,boolean enabled,VaultOptions options,Collection<VaultClient.Tracked> loaded,VaultStorage storage) {
        var player=client.player;
        if(owner!=player) { reset(); owner=player; }
        if(player==null || client.level==null || client.gameMode==null) return;
        int now=player.tickCount;
        // Keep listening for late replies even after a minecart has passed the vault.
        attempts.entrySet().removeIf(entry->{
            var vault=entry.getKey();
            if(vault.entity().isRemoved()) return true;
            var state=vault.entity().getBlockState();
            if(state.hasProperty(VaultBlock.STATE)
                && (state.getValue(VaultBlock.STATE)==VaultState.UNLOCKING || state.getValue(VaultBlock.STATE)==VaultState.EJECTING)) {
                storage.exclude(vault.key(),System.currentTimeMillis());
                return true;
            }
            return now-entry.getValue()>=CONFIRM_TICKS;
        });
        boolean drop=options.autoDrop && !options.trashItems.isEmpty();
        boolean ready=enabled && (options.autoOpen || drop) && player.isAlive() && !player.isSpectator()
            && client.isWindowActive() && client.screen==null && !client.isPaused()
            && !player.isUsingItem() && !client.options.keyUse.isDown() && !client.options.keyAttack.isDown();
        if(VaultRefill.tick(client,ready && options.autoOpen && options.quickShulker)) return;
        if(!ready || player.containerMenu!=player.inventoryMenu
            || !player.inventoryMenu.getCarried().isEmpty()) return;
        if(options.autoOpen && tryOpen(client,options,loaded,storage)) return;
        if(drop && now>=nextDrop) {
            nextDrop=now+5;
            dropOne(client,options);
        }
    }

    private boolean tryOpen(Minecraft client,VaultOptions options,Collection<VaultClient.Tracked> loaded,VaultStorage storage) {
        var player=client.player;
        Vec3 eye=player.getEyePosition();
        double reach=Math.min(options.openRange,player.blockInteractionRange());
        Target normal=null,ominous=null;
        for(var vault:loaded) {
            if(vault.entity().isRemoved()) continue;
            var pos=vault.entity().getBlockPos();
            if(!pos.closerToCenterThan(eye,reach+1) || storage.isExcluded(vault.key())) continue;
            var last=attempts.get(vault);
            if(last!=null && player.tickCount-last<RETRY_TICKS) continue;
            var state=vault.entity().getBlockState();
            if(!state.hasProperty(VaultBlock.STATE) || state.getValue(VaultBlock.STATE)!=VaultState.ACTIVE) continue;
            boolean dark=VaultClient.isOminous(state);
            if(!options.accepts(dark)) continue;
            var hit=vaultHit(eye,pos,reach);
            if(hit==null) continue;
            double distance=hit.getLocation().distanceToSqr(eye);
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
        else return first!=null && options.quickShulker && (VaultRefill.start(client,first.key)
            || (second!=null && VaultRefill.start(client,second.key)));
        return true;
    }

    static BlockHitResult vaultHit(Vec3 eye,BlockPos pos,double reach) {
        // Intersect only the vault, so an intervening wall never receives the key.
        if(new AABB(pos).distanceToSqr(eye)>reach*reach) return null;
        return AABB.clip(VAULT_SHAPE,eye,Vec3.atCenterOf(pos),pos);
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
            attempts.put(target.vault,player.tickCount);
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
