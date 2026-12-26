package dev.momohub.trade.runtime;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.platform.InventoryCompat;
import dev.momohub.Preferences;
import dev.momohub.trade.TradeOptions;
import dev.momohub.trade.VillagerProfessionCatalog;
import dev.momohub.trade.TradeSession;
import static dev.momohub.Automation.Task.TRADE;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Client-side villager auto trading, ported from autotrade-plus. Driven by the MomoHub switch. */
public final class TradeClient {
    private static Preferences prefs;
    private static boolean wasEnabled;
    private static boolean registered;

    private static int roundCooldown;
    private static int perTargetCooldown;
    private static int currentIndex;
    private static int roundStartTick = -1;
    private static int totalGameTick;
    private static final TradeSession session=new TradeSession();
    private static int pendingTradeTicks;
    private static int lastCompletedIndex = -1;
    private static TradeContext pendingTrade = TradeContext.empty();
    private static final ItemScrollerBridge favoriteTrader = new ItemScrollerBridge();
    private static List<Item> cachedDropItems = List.of();
    private static String cachedDropItemsString = "";

    private TradeClient() {}

    public static void configure(Preferences preferences) {
        prefs = preferences;
        wasEnabled = false;
        resetRoundState();
        if (!registered) {
            registered = true;
            ClientTickEvents.START_CLIENT_TICK.register(TradeClient::tick);
            ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->{
                session.attach(null,null);
                resetRoundState();
            });
        }
    }

    private static boolean enabled() {
        return prefs != null && prefs.active("trade");
    }

    private static TradeOptions options() {
        return prefs.tradeOptions();
    }

    private static void syncSession(Minecraft client) {
        var player=client.player;
        if(session.attach(client.getConnection(),player!=null && player.isAlive()?player:null)) resetRoundState();
    }

    /** A manual use supersedes an outstanding request, even on the very same villager. */
    public static void manualUse() {
        if(prefs==null || !enabled()) return;
        if(session.pending()) cancelRequest();
        if(Minecraft.getInstance().hitResult instanceof net.minecraft.world.phys.EntityHitResult) session.manualUse();
    }

    public static void opening(Screen screen) {
        if(!session.pending()) return;
        session.opened(screen instanceof MerchantScreen merchant?merchant.getMenu():null);
        if(!session.pending()) cancelRequest();
    }

    public static void onMerchantOffersUpdated(int containerId) {
        if (prefs == null) return;
        Minecraft client = Minecraft.getInstance();
        syncSession(client);
        syncEnabledState();
        LocalPlayer player = client.player;
        if (player == null || !session.pending() || !prefs.automation.owns(TRADE)) return;
        TradeOptions config = options();
        if (!enabled() || player.isSpectator() || config.fishingMode || prefs.active("soul") || shouldPauseForSneaking(config, player)) {
            cancelRequest();
            return;
        }
        if (!(ScreenCompat.current(client) instanceof MerchantScreen screen) || screen.getMenu()!=player.containerMenu
            || !session.consume(player.containerMenu,player.containerMenu.containerId,containerId)) return;

        ItemScrollerBridge.Result result = favoriteTrader.tryTrade(client, screen, config.autoCloseMerchantScreen);
        if (result==ItemScrollerBridge.Result.FAILED) {
            debug(config, player, Component.translatable("momohub.trade.debug.failed").withStyle(ChatFormatting.RED));
        } else if (result==ItemScrollerBridge.Result.ATTEMPTED) {
            session.delayDrop();
            overlay(client, "momohub.trade.action.traded");
            debug(config, player, Component.translatable("momohub.trade.debug.traded").withStyle(ChatFormatting.GREEN));
        } else {
            overlay(client, "momohub.trade.action.no_favorite");
            debug(config, player, Component.translatable("momohub.trade.debug.no_favorite").withStyle(ChatFormatting.YELLOW));
        }
        completePendingTrade();
    }

    public static void tick(Minecraft client) {
        if (prefs == null) return;
        syncSession(client);
        totalGameTick++;
        LocalPlayer player = client.player;
        MultiPlayerGameMode interaction = client.gameMode;
        syncEnabledState();
        if (player == null || !player.isAlive() || player.isSpectator() || interaction == null) {
            if(session.pending()) cancelRequest();
            return;
        }

        TradeOptions config = options();
        if (session.pending() && (!prefs.automation.owns(TRADE) || prefs.active("soul") || config.fishingMode)) cancelRequest();
        if (!enabled() || prefs.active("soul") || !prefs.automation.available(TRADE)) return;
        processPendingDrop(config);
        if (session.waitForManualUse() || waitForPendingTrade(config)) return;
        if (client.options.keyUse.isDown() || player.isUsingItem() || ScreenCompat.current(client) != null || !client.isWindowActive() || client.isPaused() || player.containerMenu!=player.inventoryMenu
            || !player.inventoryMenu.getCarried().isEmpty() || shouldPauseForSneaking(config, player)) return;
        if (roundCooldown-- > 0 || perTargetCooldown-- > 0) return;

        if (config.fishingMode) handleFishing(config, player, interaction);
        else handleVillagerTrading(config, player, interaction);
    }

    private static void syncEnabledState() {
        boolean on = enabled();
        if (on == wasEnabled) return;
        wasEnabled = on;
        if (!on && options().resumeTradeProgress) pauseRoundStateForResume();
        else if (!on) resetRoundState();
    }

    private static boolean waitForPendingTrade(TradeOptions config) {
        if (!session.pending()) return false;
        pendingTradeTicks++;
        if (pendingTradeTicks <= Math.max(20, config.villagerCooldownTicks + 20)) return true;
        completePendingTrade();
        perTargetCooldown = 5;
        return true;
    }

    private static void completePendingTrade() {
        lastCompletedIndex = currentIndex;
        advanceCurrentIndex();
        cancelRequest();
    }

    private static void cancelRequest() {
        session.cancel();
        prefs.automation.release(TRADE);
        pendingTrade = TradeContext.empty();
        pendingTradeTicks = 0;
    }

    private static boolean shouldPauseForSneaking(TradeOptions config, LocalPlayer player) {
        if (!player.isShiftKeyDown() || !config.sneak) return false;
        if (config.debug) {
            chat(player, Component.translatable(
                "momohub.trade.debug.sneak_paused",
                Component.translatable(config.fishingMode ? "momohub.trade.mode.fishing" : "momohub.trade.mode.trading")
            ).withStyle(ChatFormatting.RED));
        }
        return true;
    }

    private static void chat(LocalPlayer player, Component message) {
        player.sendSystemMessage(message);
    }

    private static void handleVillagerTrading(TradeOptions config, LocalPlayer player, MultiPlayerGameMode interaction) {
        String override=prefs.plugins==null?null:prefs.plugins.tradeEntity();
        var allowed=VillagerProfessionCatalog.allowedProfessionIds(config.villagerProfession,config.customProfessions);
        List<Entity> visible = nearby(player, Entity.class, config.tradeRange,
            entity -> entity.isAlive() && (override==null
                ? entity instanceof Villager v && isAllowedProfession(v, allowed)
                : override.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString())));

        Map<UUID,Entity> byId=new HashMap<>();
        for (Entity villager : visible) {
            UUID uuid = villager.getUUID();
            byId.put(uuid,villager);
            if (session.enqueue(uuid)) {
                debug(config, player, Component.translatable("momohub.trade.debug.queued", uuid.toString().substring(0, 8)));
            }
        }
        if (session.size()==0) return;

        int checked = 0;
        while (checked < session.size()) {
            startRoundIfNeeded(config, player);
            UUID targetUuid = session.target(currentIndex);
            Entity target=byId.get(targetUuid);
            if (target!=null) {
                tradeWith(config, player, interaction, target, targetUuid);
                return;
            }
            currentIndex = (currentIndex + 1) % session.size();
            checked++;
        }
        perTargetCooldown = 5;
    }

    private static void startRoundIfNeeded(TradeOptions config, LocalPlayer player) {
        if (currentIndex == 0 && roundStartTick == -1) {
            roundStartTick = totalGameTick;
            debug(config, player, Component.translatable("momohub.trade.debug.round_started").withStyle(ChatFormatting.GREEN));
        }
    }

    private static void tradeWith(TradeOptions config, LocalPlayer player, MultiPlayerGameMode interaction,
                                  Entity target, UUID targetUuid) {
        if(!prefs.automation.acquire(TRADE)) return;
        session.request();
        int position = currentIndex + 1;
        int total = session.size();
        pendingTrade = TradeContext.from(target, position, total);
        pendingTradeTicks = 0;
        favoriteTrader.rememberInteractionTarget(targetUuid);
        InventoryCompat.interact(interaction,player,target);
        debug(config, player, Component.translatable("momohub.trade.debug.trading",
            position, total, targetUuid.toString().substring(0, 8), String.format("%.2f", target.distanceTo(player))
        ).withStyle(ChatFormatting.GREEN));
        perTargetCooldown = config.villagerCooldownTicks;
    }

    private static void advanceCurrentIndex() {
        currentIndex++;
        if (currentIndex >= session.size()) {
            currentIndex = 0;
            roundCooldown = options().tradeCooldownTicks;
            roundStartTick = -1;
        }
    }

    private static void overlay(Minecraft client, String key) {
        ScreenCompat.overlay(client,Component.translatable(key, pendingTrade.professionText(),
            pendingTrade.position(), pendingTrade.total()), false);
    }

    private static void processPendingDrop(TradeOptions config) {
        if (session.dropDue() && config.dropMode != TradeOptions.DropMode.DISABLED && prefs.automation.use(TRADE)) {
            for (Item item : dropItems(config.dropItems)) InventoryDropper.keepOnlyOne(item);
        }
    }

    private static List<Item> dropItems(String configured) {
        String current = configured == null ? "" : configured;
        if (current.isBlank()) {
            cachedDropItems = List.of();
            cachedDropItemsString = "";
            return cachedDropItems;
        }
        if (current.equals(cachedDropItemsString)) return cachedDropItems;

        List<Item> items = new ArrayList<>();
        for (String idText : TradeOptions.list(current)) {
            Identifier id = Identifier.tryParse(idText);
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                Item item = BuiltInRegistries.ITEM.getValue(id);
                if (item != Items.AIR) items.add(item);
            }
        }
        cachedDropItems = items;
        cachedDropItemsString = current;
        return cachedDropItems;
    }

    private static void handleFishing(TradeOptions config, LocalPlayer player, MultiPlayerGameMode interaction) {
        ItemStack held = player.getMainHandItem();
        if (held.getItem() != Items.WATER_BUCKET) {
            perTargetCooldown = 20;
            return;
        }
        AbstractFish nearest = nearby(player, AbstractFish.class, config.tradeRange, fish -> fish.isAlive()).stream()
            .min(Comparator.comparingDouble(fish -> fish.distanceTo(player))).orElse(null);
        if (nearest == null) {
            perTargetCooldown = 10;
            return;
        }
        if(prefs.automation.use(TRADE)) InventoryCompat.interact(interaction,player,nearest);
        perTargetCooldown = config.villagerCooldownTicks;
    }

    private static <T extends Entity> List<T> nearby(LocalPlayer player, Class<T> type, double range,
                                                     java.util.function.Predicate<? super T> filter) {
        Vec3 center = new Vec3(player.getX(), player.getY(), player.getZ());
        AABB box = new AABB(center.add(-range, -range, -range), center.add(range, range, range));
        return player.level().getEntitiesOfClass(type, box, entity -> entity.distanceTo(player) <= range && filter.test(entity));
    }

    private static boolean isAllowedProfession(Villager villager, Set<String> allowed) {
        if (allowed == null || allowed.isEmpty()) return true;
        Holder<VillagerProfession> profession = villager.getVillagerData().profession();
        Identifier id = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession.value());
        return id != null && allowed.contains(id.toString());
    }

    private static void resetRoundState() {
        roundCooldown = 0;
        perTargetCooldown = 0;
        currentIndex = 0;
        lastCompletedIndex = -1;
        roundStartTick = -1;
        session.clear();
        cachedDropItems = List.of();
        cachedDropItemsString = "";
        cancelRequest();
    }

    private static void pauseRoundStateForResume() {
        roundCooldown = 0;
        perTargetCooldown = 0;
        cancelRequest();
        session.pause();
        if (session.size()==0) {
            currentIndex = 0;
            lastCompletedIndex = -1;
            roundStartTick = -1;
            return;
        }
        int resume = lastCompletedIndex >= 0 ? lastCompletedIndex : currentIndex;
        currentIndex = Math.clamp(resume, 0, session.size() - 1);
        if (currentIndex == 0) roundStartTick = -1;
    }

    private static void debug(TradeOptions config, LocalPlayer player, Component message) {
        if (config.debug) chat(player, message);
    }

    private record TradeContext(UUID targetUuid, String professionId, int position, int total) {
        static TradeContext empty() { return new TradeContext(null, "", 0, 0); }

        static TradeContext from(Entity entity, int position, int total) {
            if(!(entity instanceof Villager villager))
                return new TradeContext(entity.getUUID(),BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(),position,total);
            Holder<VillagerProfession> profession = villager.getVillagerData().profession();
            Identifier id = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession.value());
            return new TradeContext(villager.getUUID(), id == null ? "" : id.toString(), position, total);
        }

        Component professionText() {
            if (professionId.isBlank()) return Component.translatable("momohub.trade.profession.unknown");
            String name = VillagerProfessionCatalog.chineseName(professionId);
            return name == null ? Component.literal(professionId) : Component.literal(name);
        }
    }
}
