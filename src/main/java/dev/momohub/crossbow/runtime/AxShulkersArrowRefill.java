package dev.momohub.crossbow.runtime;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.platform.InventoryCompat;
import dev.momohub.Preferences;
import dev.momohub.platform.ContainerGuard;
import static dev.momohub.Automation.Task.CROSSBOW;
import dev.momohub.crossbow.RefillPlan;

import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;

public final class AxShulkersArrowRefill {
    private static final int OPEN_TIMEOUT_TICKS = 20;
    private static final int FAILURE_RETRY_TICKS = 100;
    // Player inventory slots in visual order: main inventory rows left to right,
    // top to bottom, then the hotbar.
    private static final int[] VISUAL_ORDER = buildVisualOrder();
    private static State state = State.IDLE;
    private static int nextShulkerVisualIndex;
    private static int openInventorySlot = -1;
    private static int waitTicks;
    private static int retryCooldown;

    private AxShulkersArrowRefill() {
    }

    private static int[] buildVisualOrder() {
        int[] slots = new int[Inventory.INVENTORY_SIZE];
        int index = 0;
        for (int slot = 9; slot < Inventory.INVENTORY_SIZE; slot++) {
            slots[index++] = slot;
        }
        for (int slot = 0; slot < 9; slot++) {
            slots[index++] = slot;
        }
        return slots;
    }

    private static Preferences prefs;
    private static AbstractContainerMenu owned;
    private static LocalPlayer owner;
    private static ItemStack selected=ItemStack.EMPTY;
    private static ItemStack requestedBox=ItemStack.EMPTY;
    private static boolean received;

    public static void received(int id,int slots) {
        if(owned!=null && owned.containerId==id && slots==owned.slots.size()) received=true;
    }

    public static void configure(Preferences settings) { prefs=settings; }

    public static boolean busy() { return state!=State.IDLE; }

    public static boolean shouldFire(Minecraft client) {
        if(prefs==null) return false;
        LocalPlayer player=client.player;
        if(owner!=player || (busy() && !prefs.automation.owns(CROSSBOW))) { resetState(); owner=player; }
        if(!prefs.automation.available(CROSSBOW)) return false;
        boolean enabled=prefs.active("crossbow") && !prefs.active("soul") && player!=null && player.isAlive()
            && client.isWindowActive() && ScreenCompat.current(client)==null && client.options.keyUse.isDown();
        if(!enabled && state==State.IDLE) { retryCooldown=0; return false; }
        ItemStack bow=ItemStack.EMPTY;
        if(enabled) {
            if(player.getMainHandItem().getItem() instanceof CrossbowItem) bow=player.getMainHandItem();
            else if(player.getOffhandItem().getItem() instanceof CrossbowItem) bow=player.getOffhandItem();
        }
        if(tick(client,bow,prefs.crossbowOptions().refill,enabled)) return false;
        return !bow.isEmpty() && player.containerMenu==player.inventoryMenu
            && player.inventoryMenu.getCarried().isEmpty() && prefs.automation.use(CROSSBOW);
    }

    private static boolean tick(Minecraft client, ItemStack crossbow, boolean enabled, boolean useKeyDown) {
        LocalPlayer player = client.player;
        MultiPlayerGameMode gameMode = client.gameMode;
        if (player == null || gameMode == null) {
            resetState();
            return false;
        }

        boolean triggerActive = enabled && useKeyDown && !crossbow.isEmpty();
        if (state != State.IDLE && !triggerActive) {
            abort(player, gameMode);
            return true;
        }

        return switch (state) {
            case WAITING_FOR_CONTAINER -> waitForContainer(client, player, gameMode);
            case SEARCHING_CONTAINER -> searchContainer(player, gameMode);
            case TRYING_NEXT_SHULKER -> tryNextShulker(client, player, gameMode);
            case IDLE -> startIfNeeded(client, player, gameMode, crossbow, triggerActive);
        };
    }

    public static boolean shouldSuppressScreen(Minecraft client, Screen newScreen) {
        if (state != State.WAITING_FOR_CONTAINER || client.player!=owner || ScreenCompat.current(client)!=null
            || client.player == null
            || !(newScreen instanceof AbstractContainerScreen<?> containerScreen)
            || client.player.containerMenu != containerScreen.getMenu()
            || !prefs.automation.owns(CROSSBOW)
            || !ContainerGuard.layout(client.player.containerMenu,client.player.getInventory())) {
            return false;
        }

        selected=ItemStack.EMPTY;
        received=false;
        owned=client.player.containerMenu;
        state = State.SEARCHING_CONTAINER;
        waitTicks = 0;
        return true;
    }

    private static boolean startIfNeeded(
        Minecraft client,
        LocalPlayer player,
        MultiPlayerGameMode gameMode,
        ItemStack crossbow,
        boolean triggerActive
    ) {
        if (!triggerActive) {
            retryCooldown = 0;
            return false;
        }

        if (ScreenCompat.current(client) != null
            || player.containerMenu != player.inventoryMenu
            || !player.inventoryMenu.getCarried().isEmpty()
            || CrossbowItem.isCharged(crossbow)
            || !player.getProjectile(crossbow).isEmpty()) {
            retryCooldown = 0;
            return false;
        }

        if (retryCooldown > 0) {
            retryCooldown--;
            return false;
        }

        if(!prefs.automation.acquire(CROSSBOW)) return false;
        nextShulkerVisualIndex = 0;
        return tryNextShulker(client, player, gameMode);
    }

    private static boolean tryNextShulker(Minecraft client, LocalPlayer player, MultiPlayerGameMode gameMode) {
        if (ScreenCompat.current(client) != null || player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()) {
            finish(false);
            return true;
        }

        Inventory inventory = player.getInventory();
        while (nextShulkerVisualIndex < VISUAL_ORDER.length) {
            int inventorySlot = VISUAL_ORDER[nextShulkerVisualIndex++];
            if (!inventory.getItem(inventorySlot).is(ItemTags.SHULKER_BOXES)) {
                continue;
            }

            OptionalInt menuSlot = player.inventoryMenu.findSlot(inventory, inventorySlot);
            if (menuSlot.isEmpty()) {
                continue;
            }

            requestedBox=inventory.getItem(inventorySlot).copy();
            openInventorySlot = inventorySlot;
            waitTicks = 0;
            state = State.WAITING_FOR_CONTAINER;
            InventoryCompat.pickup(gameMode,player.inventoryMenu.containerId,menuSlot.getAsInt(),1,player);
            return true;
        }

        // No shulker box held projectiles: fall back to loose firework rockets.
        finish(tryTakeLooseFirework(player, gameMode));
        return true;
    }

    private static boolean waitForContainer(Minecraft client, LocalPlayer player, MultiPlayerGameMode gameMode) {
        if (ScreenCompat.current(client) != null) {
            closeOrRollback(player, gameMode);
            finish(false);
        } else if (++waitTicks >= OPEN_TIMEOUT_TICKS) {
            closeOrRollback(player, gameMode);
            finish(false);
        }
        return true;
    }

    private static boolean searchContainer(LocalPlayer player, MultiPlayerGameMode gameMode) {
        AbstractContainerMenu containerMenu = player.containerMenu;
        if (containerMenu!=owned || !ContainerGuard.layout(containerMenu,player.getInventory())
            || !containerMenu.getCarried().isEmpty()) {
            if(containerMenu==owned) player.closeContainer();
            finish(false);
            return true;
        }
        waitTicks++;
        if(selected.isEmpty()) {
            if(!received && waitTicks<OPEN_TIMEOUT_TICKS) return true;
            if(!received || !ContainerGuard.matchesBox(requestedBox,i->containerMenu.getSlot(i).getItem())) {
                player.closeContainer();
                finish(false);
                return true;
            }
            int first=findProjectileSlot(containerMenu,27);
            if(first>=0) selected=containerMenu.getSlot(first).getItem().copy();
        }
        if(!selected.isEmpty()) {
            ItemStack sample=selected;
            var plan=RefillPlan.choose(prefs.crossbowOptions().amount,sample.getMaxStackSize(),i->{
                var stack=containerMenu.getSlot(i).getItem();
                return ItemStack.isSameItemSameComponents(sample,stack)?stack.getCount():0;
            });
            if(plan.target()<0) {
                player.closeContainer();
                finish(false);
                return true;
            }
            if(plan.donor()>=0) {
                // Merge one pair per tick. Put overflow back in the donor slot.
                int before=containerMenu.getSlot(plan.target()).getItem().getCount();
                pickup(player,gameMode,plan.donor(),0);
                pickup(player,gameMode,plan.target(),0);
                if(!containerMenu.getCarried().isEmpty()) pickup(player,gameMode,plan.donor(),0);
                if(containerMenu.getSlot(plan.target()).getItem().getCount()>before && waitTicks<30) return true;
                player.closeContainer();
                finish(false);
                return true;
            }
            boolean moved=takeAmmo(containerMenu,plan,player,gameMode);
            player.closeContainer();
            finish(moved);
            return true;
        }

        player.closeContainer();
        state = State.TRYING_NEXT_SHULKER;
        waitTicks = 0;
        return true;
    }

    private static void pickup(LocalPlayer player, MultiPlayerGameMode gameMode, int slot,int button) {
        InventoryCompat.pickup(gameMode,player.containerMenu.containerId,slot,button,player);
    }

    private static boolean takeAmmo(AbstractContainerMenu menu,RefillPlan plan,LocalPlayer player,MultiPlayerGameMode gameMode) {
        int hand=getFreeHandSlot(player);
        int source=plan.target();
        var inventory=player.getInventory();
        var original=menu.getSlot(source).getItem().copy();
        boolean partial=original.getCount()>plan.amount();
        if(partial || !inventory.getItem(hand).isEmpty()) {
            // Keep existing equipment in the player's inventory. Never swap it into a box.
            int spare=-1;
            for(int slot:VISUAL_ORDER) {
                if(slot==hand || slot==openInventorySlot || !inventory.getItem(slot).isEmpty()) continue;
                spare=menu.findSlot(inventory,slot).orElse(-1);
                if(spare>=0) break;
            }
            if(spare<0) return false;
            if(partial) {
                int remainder=original.getCount()-plan.amount();
                int clicks=Math.min(remainder,plan.amount());
                pickup(player,gameMode,source,0);
                for(int i=0;i<clicks;i++) pickup(player,gameMode,remainder<plan.amount()?source:spare,1);
                pickup(player,gameMode,remainder<plan.amount()?spare:source,0);
                if(!menu.getCarried().isEmpty() || menu.getSlot(spare).getItem().getCount()!=plan.amount()) return false;
                source=spare;
            } else {
                InventoryCompat.swap(gameMode,menu.containerId,spare,hand,player);
                if(!inventory.getItem(hand).isEmpty()) return false;
            }
        }
        InventoryCompat.swap(gameMode,menu.containerId,source,hand,player);
        return ItemStack.isSameItemSameComponents(inventory.getItem(hand),original)
            && inventory.getItem(hand).getCount()==plan.amount();
    }

    private static boolean tryTakeLooseFirework(LocalPlayer player, MultiPlayerGameMode gameMode) {
        Inventory inventory = player.getInventory();
        int swapButton = getFreeHandSlot(player);
        for (int visualIndex = 0; visualIndex < VISUAL_ORDER.length; visualIndex++) {
            int inventorySlot = VISUAL_ORDER[visualIndex];
            if (!isExplosiveFirework(inventory.getItem(inventorySlot))) {
                continue;
            }

            OptionalInt menuSlot = player.inventoryMenu.findSlot(inventory, inventorySlot);
            if (menuSlot.isEmpty()) {
                continue;
            }

            InventoryCompat.swap(gameMode,player.inventoryMenu.containerId,menuSlot.getAsInt(),swapButton,player);
            return isFreeHandHoldingFirework(player);
        }
        return false;
    }

    private static int getFreeHandSlot(LocalPlayer player) {
        // The firing crossbow is in the main hand unless it is only in the offhand.
        if (player.getMainHandItem().getItem() instanceof CrossbowItem) {
            return Inventory.SLOT_OFFHAND;
        }
        return player.getInventory().getSelectedSlot();
    }

    private static boolean isFreeHandHoldingFirework(LocalPlayer player) {
        ItemStack mainHandItem = player.getMainHandItem();
        if (mainHandItem.getItem() instanceof CrossbowItem) {
            return isProjectileFirework(player.getOffhandItem());
        }
        return isProjectileFirework(mainHandItem);
    }

    private static int findProjectileSlot(AbstractContainerMenu menu, int shulkerSlotCount) {
        for (int slot = 0; slot < shulkerSlotCount; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (stack.is(ItemTags.ARROWS) || isExplosiveFirework(stack)) {
                return slot;
            }
        }
        return -1;
    }

    private static boolean isProjectileFirework(ItemStack stack) {
        return stack.is(Items.FIREWORK_ROCKET);
    }

    private static boolean isExplosiveFirework(ItemStack stack) {
        // Skip plain flight-duration rockets (the three gunpowder recipes):
        // only take fireworks that actually carry explosion effects.
        if (!isProjectileFirework(stack)) {
            return false;
        }

        Fireworks fireworks = stack.get(DataComponents.FIREWORKS);
        return fireworks != null && !fireworks.explosions().isEmpty();
    }

    private static void rollbackInventoryClick(LocalPlayer player, MultiPlayerGameMode gameMode) {
        if (openInventorySlot < 0 || player.containerMenu != player.inventoryMenu) {
            return;
        }

        OptionalInt menuSlot = player.inventoryMenu.findSlot(player.getInventory(), openInventorySlot);
        if (menuSlot.isPresent()
            && ItemStack.matches(player.inventoryMenu.getCarried(),requestedBox)
            && player.inventoryMenu.getSlot(menuSlot.getAsInt()).getItem().isEmpty()) {
            InventoryCompat.pickup(gameMode,player.inventoryMenu.containerId,menuSlot.getAsInt(),1,player);
        }
    }

    private static void abort(LocalPlayer player, MultiPlayerGameMode gameMode) {
        if (state == State.WAITING_FOR_CONTAINER || state == State.SEARCHING_CONTAINER) {
            closeOrRollback(player, gameMode);
        }
        resetState();
    }

    private static void closeOrRollback(LocalPlayer player, MultiPlayerGameMode gameMode) {
        if (player.containerMenu == owned) {
            player.closeContainer();
        } else {
            rollbackInventoryClick(player, gameMode);
        }
    }

    private static void finish(boolean success) {
        resetState();
        retryCooldown = success ? 0 : FAILURE_RETRY_TICKS;
    }

    private static void resetState() {
        prefs.automation.release(CROSSBOW);
        state = State.IDLE;
        owned=null;
        requestedBox=selected=ItemStack.EMPTY;
        received=false;
        nextShulkerVisualIndex = 0;
        openInventorySlot = -1;
        waitTicks = 0;
        retryCooldown = 0;
    }

    private enum State {
        IDLE,
        WAITING_FOR_CONTAINER,
        SEARCHING_CONTAINER,
        TRYING_NEXT_SHULKER
    }
}
