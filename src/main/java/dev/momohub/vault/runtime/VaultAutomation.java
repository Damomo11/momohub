package dev.momohub.vault.runtime;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.platform.InventoryCompat;
import dev.momohub.Automation;
import static dev.momohub.Automation.Task.VAULT;

import dev.momohub.vault.VaultGeometry;
import dev.momohub.vault.VaultKey;
import dev.momohub.vault.VaultOptions;
import dev.momohub.vault.VaultStorage;
import dev.momohub.vault.VaultTrash;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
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
    private final Map<VaultClient.Tracked,Integer> pending=new HashMap<>();
    // A key used before activation cannot unlock a vanilla vault. Keep that probe separate.
    private enum Visit { PROBED, WAITING, RETRY, DONE }
    private final Map<VaultKey,Visit> visits=new HashMap<>();
    private LocalPlayer owner;
    private int nextDrop;
    private boolean usingKey;

    boolean usingKey() { return usingKey; }

    static boolean acceptsScreen(Minecraft client) {
        var screen=ScreenCompat.current(client);
        return acceptsScreenType(screen==null?null:screen.getClass());
    }

    static boolean acceptsScreenType(Class<? extends Screen> screen) {
        return screen==null || ChatScreen.class.isAssignableFrom(screen);
    }

    void reset() {
        owner=null;
        nextDrop=0;
        pending.clear();
        visits.clear();
        VaultRefill.reset();
    }

    void resetNearby(BlockPos center,int radius) {
        visits.keySet().removeIf(key->VaultGeometry.inRange(key,center.getX(),center.getY(),center.getZ(),radius));
        pending.keySet().removeIf(v->VaultGeometry.inRange(v.key(),center.getX(),center.getY(),center.getZ(),radius));
    }

    void updateReach(Vec3 eye,double reach) {
        visits.keySet().removeIf(key->new AABB(new BlockPos(key.x(),key.y(),key.z())).distanceToSqr(eye)>reach*reach);
    }

    void attempted(VaultClient.Tracked vault,int tick) {
        boolean active=vault.entity().getBlockState().getValue(VaultBlock.STATE)==VaultState.ACTIVE;
        var next=visits.get(vault.key())==Visit.RETRY?Visit.DONE:Visit.WAITING;
        visits.put(vault.key(),active?next:Visit.PROBED);
        pending.put(vault,tick);
    }

    void tick(Minecraft client,boolean enabled,VaultOptions options,Collection<VaultClient.Tracked> loaded,VaultStorage storage,Automation actions) {
        var player=client.player;
        if(owner!=player || player==null || !player.isAlive() || client.gameMode==null) {
            reset();
            actions.release(VAULT);
            owner=player;
        }
        if(player==null || client.level==null || client.gameMode==null) return;
        int now=player.tickCount;
        if(!enabled || !options.autoOpen) visits.clear();
        else if(!visits.isEmpty()) updateReach(player.getEyePosition(),Math.min(options.openRange,player.blockInteractionRange()));
        pollConfirmations(now,storage);
        boolean ready=enabled && options.automationEnabled() && player.isAlive() && !player.isSpectator()
            && acceptsScreen(client) && !client.isPaused()
            && !player.isUsingItem() && !client.options.keyUse.isDown() && !client.options.keyAttack.isDown();
        if(VaultRefill.busy()) {
            if(!actions.owns(VAULT)) VaultRefill.reset();
            else VaultRefill.tick(client,ready && options.autoOpen && options.quickShulker);
            if(!VaultRefill.busy()) actions.release(VAULT);
            return;
        }
        if(!actions.available(VAULT)) return;
        if(!ready || player.containerMenu!=player.inventoryMenu
            || !player.inventoryMenu.getCarried().isEmpty()) return;
        if(options.autoOpen && tryOpen(client,options,loaded,actions)) return;
        if(options.autoDrop && !options.trashItems.isEmpty() && now>=nextDrop) {
            nextDrop=now+5;
            dropOne(client,options,actions);
        }
    }

    // Keep listening for late replies even after a minecart has passed the vault.
    void pollConfirmations(int now,VaultStorage storage) {
        pending.entrySet().removeIf(entry->{
            var vault=entry.getKey();
            if(vault.entity().isRemoved()) return true;
            var state=vault.entity().getBlockState();
            if(state.hasProperty(VaultBlock.STATE)
                && (state.getValue(VaultBlock.STATE)==VaultState.UNLOCKING || state.getValue(VaultBlock.STATE)==VaultState.EJECTING)) {
                visits.replace(vault.key(),Visit.DONE);
                storage.exclude(vault.key(),System.currentTimeMillis());
                return true;
            }
            int elapsed=now-entry.getValue();
            if(elapsed>=RETRY_TICKS) visits.replace(vault.key(),Visit.WAITING,Visit.RETRY);
            return elapsed>=CONFIRM_TICKS;
        });
    }

    BlockHitResult candidateHit(VaultClient.Tracked vault,Vec3 eye,double reach,VaultOptions options) {
        var entity=vault.entity();
        var pos=entity.getBlockPos();
        if(entity.isRemoved() || !pos.closerToCenterThan(eye,reach+1)) return null;
        var state=entity.getBlockState();
        if(!state.hasProperty(VaultBlock.STATE) || !options.accepts(VaultClient.isOminous(state))) return null;
        var phase=state.getValue(VaultBlock.STATE);
        if(phase==VaultState.UNLOCKING || phase==VaultState.EJECTING) return null;
        var visit=visits.get(vault.key());
        if(visit!=null && (phase!=VaultState.ACTIVE || (visit!=Visit.PROBED && visit!=Visit.RETRY))) return null;
        return vaultHit(eye,pos,reach);
    }

    private boolean tryOpen(Minecraft client,VaultOptions options,Collection<VaultClient.Tracked> loaded,Automation actions) {
        var player=client.player;
        Vec3 eye=player.getEyePosition();
        double reach=Math.min(options.openRange,player.blockInteractionRange());
        Target normal=null,ominous=null;
        for(var vault:loaded) {
            var hit=candidateHit(vault,eye,reach,options);
            if(hit==null) continue;
            boolean dark=VaultClient.isOminous(vault.entity().getBlockState());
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
        Target usable=first!=null && first.slot>=0 ? first : second;
        if(usable!=null && usable.slot>=0) {
            if(!actions.use(VAULT)) return false;
            use(client,usable);
        } else return first!=null && options.quickShulker && (VaultRefill.start(client,first.key,actions)
            || (second!=null && VaultRefill.start(client,second.key,actions)));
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
            InventoryCompat.swap(client.gameMode,menu.containerId,source,selected,player);
        }
        try {
            if(!player.getItemInHand(hand).is(target.key)) return;
            // The use callback fires before the server accepts the key.
            usingKey=true;
            attempted(target.vault,player.tickCount);
            client.gameMode.useItemOn(player,hand,target.hit);
        } finally {
            usingKey=false;
            if(swap && player.containerMenu==menu)
                InventoryCompat.swap(client.gameMode,menu.containerId,source,selected,player);
        }
    }

    static boolean disposable(ItemStack stack,VaultOptions options) {
        if(stack.isEmpty() || stack.is(Items.TRIAL_KEY) || stack.is(Items.OMINOUS_TRIAL_KEY)
            || stack.is(ItemTags.SHULKER_BOXES) || stack.has(DataComponents.CONTAINER)
            || stack.has(DataComponents.CUSTOM_NAME)) return false;
        if(stack.is(Items.TIPPED_ARROW)) {
            var potion=stack.get(DataComponents.POTION_CONTENTS);
            if(potion==null || !potion.getAllEffects().iterator().hasNext()) return false;
            boolean poison=potion.is(Potions.POISON) || potion.is(Potions.LONG_POISON) || potion.is(Potions.STRONG_POISON);
            return options.trashItems.contains(poison?VaultTrash.POISON_ARROWS:VaultTrash.OTHER_TIPPED_ARROWS);
        }
        if(!options.trashItems.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) return false;
        if(stack.is(Items.DIAMOND_AXE) || stack.is(Items.DIAMOND_CHESTPLATE)) {
            var enchants=stack.get(DataComponents.ENCHANTMENTS);
            if(enchants!=null && enchants.keySet().size()>=3) return false;
        }
        if(stack.is(Items.ENCHANTED_BOOK)) {
            var enchants=stack.get(DataComponents.STORED_ENCHANTMENTS);
            return enchants!=null && !enchants.isEmpty()
                && enchants.keySet().stream().noneMatch(e->e.is(Enchantments.WIND_BURST));
        }
        return true;
    }

    static boolean canDrop(int slot,int selected,ItemStack stack,VaultOptions options) {
        return slot>=0 && slot<Inventory.INVENTORY_SIZE
            && (slot!=selected || stack.is(Items.GOLDEN_CARROT)) && disposable(stack,options);
    }

    private static void dropOne(Minecraft client,VaultOptions options,Automation actions) {
        var player=client.player;
        var inv=player.getInventory();
        var menu=player.inventoryMenu;
        for(int i=0;i<Inventory.INVENTORY_SIZE;i++) {
            var stack=inv.getItem(i);
            if(!canDrop(i,inv.getSelectedSlot(),stack,options)) continue;
            int slot=menu.findSlot(inv,i).orElse(-1);
            if(slot<0 || !menu.getSlot(slot).mayPickup(player)) continue;
            if(actions.use(VAULT)) InventoryCompat.drop(client.gameMode,menu.containerId,slot,1,player);
            return;
        }
    }
}
